package cl.donaciones.kafkaadmin.service;

import cl.donaciones.kafkaadmin.dto.KafkaAdminDTOs.*;
import cl.donaciones.kafkaadmin.exception.KafkaUnavailableException;
import cl.donaciones.kafkaadmin.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.errors.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class KafkaAdminServiceImpl implements KafkaAdminService {

    /** Nombres válidos de tópico en Kafka (máx. 249 caracteres). */
    private static final Pattern TOPIC_NAME = Pattern.compile("[a-zA-Z0-9._-]{1,249}");

    private final Admin admin;

    @Value("${kafka.request-timeout-ms}")
    private long timeoutMs = 10_000;

    @Override
    public List<TopicSummary> listarTopics() {
        Set<String> nombres = await(admin.listTopics().names());
        return await(admin.describeTopics(nombres).allTopicNames()).values().stream()
                .filter(t -> !t.isInternal())
                .map(t -> new TopicSummary(t.name(), t.partitions().size(), replicationFactor(t)))
                .sorted(Comparator.comparing(TopicSummary::getName))
                .toList();
    }

    @Override
    public TopicDetail obtenerTopic(String name) {
        validarNombre(name);
        TopicDescription d = await(admin.describeTopics(List.of(name)).allTopicNames()).get(name);
        ConfigResource recurso = new ConfigResource(ConfigResource.Type.TOPIC, name);
        Map<String, String> configs = new TreeMap<>();
        await(admin.describeConfigs(List.of(recurso)).all()).get(recurso).entries()
                .forEach(e -> configs.put(e.name(), e.value()));

        List<PartitionInfo> particiones = d.partitions().stream()
                .map(p -> new PartitionInfo(p.partition(),
                        p.leader() == null ? -1 : p.leader().id(),
                        p.replicas().stream().map(n -> n.id()).toList(),
                        p.isr().stream().map(n -> n.id()).toList()))
                .toList();
        return new TopicDetail(name, d.partitions().size(), replicationFactor(d), particiones, configs);
    }

    @Override
    public OperationResponse crearTopic(TopicRequest req) {
        validarNombre(req.getName());
        NewTopic topic = new NewTopic(req.getName(), req.getPartitions(), req.getReplicationFactor())
                .configs(req.getConfigs() == null ? Map.of() : req.getConfigs());
        await(admin.createTopics(List.of(topic)).all());
        log.info("Tópico creado: {} ({} particiones, {} réplicas)",
                req.getName(), req.getPartitions(), req.getReplicationFactor());
        return new OperationResponse("CREATED", req.getName(), "Tópico creado");
    }

    @Override
    public OperationResponse aumentarParticiones(String name, int partitions) {
        validarNombre(name);
        await(admin.createPartitions(Map.of(name, NewPartitions.increaseTo(partitions))).all());
        log.info("Particiones de {} aumentadas a {}", name, partitions);
        return new OperationResponse("UPDATED", name, "Particiones aumentadas a " + partitions);
    }

    @Override
    public OperationResponse modificarConfig(String name, Map<String, String> configs) {
        validarNombre(name);
        ConfigResource recurso = new ConfigResource(ConfigResource.Type.TOPIC, name);
        List<AlterConfigOp> ops = configs.entrySet().stream()
                .map(e -> new AlterConfigOp(new ConfigEntry(e.getKey(), e.getValue()), AlterConfigOp.OpType.SET))
                .toList();
        await(admin.incrementalAlterConfigs(Map.of(recurso, ops)).all());
        log.info("Configuración de {} modificada: {}", name, configs.keySet());
        return new OperationResponse("UPDATED", name, "Configuración modificada: " + configs.keySet());
    }

    @Override
    public void eliminarTopic(String name) {
        validarNombre(name);
        await(admin.deleteTopics(List.of(name)).all());
        log.info("Tópico eliminado: {}", name);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    /** Rechaza nombres mal formados y los tópicos internos de Kafka (__consumer_offsets, ...). */
    private static void validarNombre(String name) {
        if (name == null || !TOPIC_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Nombre de tópico inválido: solo letras, números, '.', '_' y '-' (máx. 249)");
        }
        if (name.startsWith("__")) {
            throw new IllegalArgumentException("Los tópicos internos de Kafka (prefijo '__') no se pueden administrar");
        }
    }

    private static int replicationFactor(TopicDescription t) {
        return t.partitions().isEmpty() ? 0 : t.partitions().get(0).replicas().size();
    }

    /** Espera el resultado y traduce los errores de Kafka a las excepciones del microservicio. */
    private <T> T await(KafkaFuture<T> future) {
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new KafkaUnavailableException("Operación interrumpida");
        } catch (TimeoutException e) {
            throw new KafkaUnavailableException("Kafka no respondió a tiempo");
        } catch (ExecutionException e) {
            Throwable causa = e.getCause();
            if (causa instanceof UnknownTopicOrPartitionException) {
                throw new ResourceNotFoundException("El tópico no existe");
            }
            if (causa instanceof TopicExistsException) {
                throw new IllegalStateException("El tópico ya existe");
            }
            if (causa instanceof InvalidRequestException || causa instanceof InvalidTopicException
                    || causa instanceof InvalidConfigurationException || causa instanceof InvalidPartitionsException
                    || causa instanceof InvalidReplicationFactorException) {
                throw new IllegalArgumentException(causa.getMessage());
            }
            throw new KafkaUnavailableException("Kafka rechazó la operación: " + causa.getMessage());
        }
    }
}
