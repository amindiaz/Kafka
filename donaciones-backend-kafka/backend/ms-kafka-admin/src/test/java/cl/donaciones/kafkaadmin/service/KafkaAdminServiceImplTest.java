package cl.donaciones.kafkaadmin.service;

import cl.donaciones.kafkaadmin.dto.KafkaAdminDTOs.*;
import cl.donaciones.kafkaadmin.exception.KafkaUnavailableException;
import cl.donaciones.kafkaadmin.exception.ResourceNotFoundException;
import org.apache.kafka.clients.admin.*;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.config.ConfigResource;
import org.apache.kafka.common.errors.TimeoutException;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.apache.kafka.common.internals.KafkaFutureImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KafkaAdminServiceImplTest {

    @Mock Admin admin;
    @InjectMocks KafkaAdminServiceImpl service;

    private static <T> KafkaFuture<T> fallo(Throwable t) {
        KafkaFutureImpl<T> f = new KafkaFutureImpl<>();
        f.completeExceptionally(t);
        return f;
    }

    @Test
    @SuppressWarnings("unchecked")
    void crearTopic_envia_particiones_replicas_y_configs() {
        CreateTopicsResult res = mock(CreateTopicsResult.class);
        when(res.all()).thenReturn(KafkaFuture.completedFuture(null));
        when(admin.createTopics(any(Collection.class))).thenReturn(res);

        TopicRequest req = new TopicRequest();
        req.setName("pedidos");
        req.setPartitions(3);
        req.setReplicationFactor((short) 3);
        req.setConfigs(Map.of("retention.ms", "60000"));

        OperationResponse out = service.crearTopic(req);

        ArgumentCaptor<Collection<NewTopic>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(admin).createTopics(captor.capture());
        NewTopic nt = captor.getValue().iterator().next();
        assertThat(nt.name()).isEqualTo("pedidos");
        assertThat(nt.numPartitions()).isEqualTo(3);
        assertThat(nt.replicationFactor()).isEqualTo((short) 3);
        assertThat(nt.configs()).containsEntry("retention.ms", "60000");
        assertThat(out.getAction()).isEqualTo("CREATED");
    }

    @Test
    void crearTopic_yaExistente_lanzaConflicto() {
        CreateTopicsResult res = mock(CreateTopicsResult.class);
        when(res.all()).thenReturn(fallo(new TopicExistsException("x")));
        when(admin.createTopics(any(Collection.class))).thenReturn(res);

        TopicRequest req = new TopicRequest();
        req.setName("pedidos");

        assertThatThrownBy(() -> service.crearTopic(req)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nombreInvalido_oInterno_lanzaIllegalArgument_sinTocarKafka() {
        TopicRequest req = new TopicRequest();
        req.setName("nombre con espacios");
        assertThatThrownBy(() -> service.crearTopic(req)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.eliminarTopic("__consumer_offsets")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(admin);
    }

    @Test
    void eliminarTopic_inexistente_lanzaNotFound() {
        DeleteTopicsResult res = mock(DeleteTopicsResult.class);
        when(res.all()).thenReturn(fallo(new UnknownTopicOrPartitionException("x")));
        when(admin.deleteTopics(any(Collection.class))).thenReturn(res);

        assertThatThrownBy(() -> service.eliminarTopic("fantasma")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void eliminarTopic_existente_loElimina() {
        DeleteTopicsResult res = mock(DeleteTopicsResult.class);
        when(res.all()).thenReturn(KafkaFuture.completedFuture(null));
        when(admin.deleteTopics(any(Collection.class))).thenReturn(res);

        service.eliminarTopic("pedidos");

        verify(admin).deleteTopics(List.of("pedidos"));
    }

    @Test
    void aumentarParticiones_pide_el_nuevo_total() {
        CreatePartitionsResult res = mock(CreatePartitionsResult.class);
        when(res.all()).thenReturn(KafkaFuture.completedFuture(null));
        when(admin.createPartitions(any(Map.class))).thenReturn(res);

        OperationResponse out = service.aumentarParticiones("pedidos", 6);

        ArgumentCaptor<Map<String, NewPartitions>> captor = ArgumentCaptor.forClass(Map.class);
        verify(admin).createPartitions(captor.capture());
        assertThat(captor.getValue().get("pedidos").totalCount()).isEqualTo(6);
        assertThat(out.getAction()).isEqualTo("UPDATED");
    }

    @Test
    void modificarConfig_usa_SET_incremental() {
        AlterConfigsResult res = mock(AlterConfigsResult.class);
        when(res.all()).thenReturn(KafkaFuture.completedFuture(null));
        when(admin.incrementalAlterConfigs(any(Map.class))).thenReturn(res);

        service.modificarConfig("pedidos", Map.of("retention.ms", "1000"));

        ArgumentCaptor<Map<ConfigResource, Collection<AlterConfigOp>>> captor = ArgumentCaptor.forClass(Map.class);
        verify(admin).incrementalAlterConfigs(captor.capture());
        AlterConfigOp op = captor.getValue().values().iterator().next().iterator().next();
        assertThat(op.opType()).isEqualTo(AlterConfigOp.OpType.SET);
        assertThat(op.configEntry().name()).isEqualTo("retention.ms");
        assertThat(op.configEntry().value()).isEqualTo("1000");
    }

    @Test
    void kafkaCaido_lanzaKafkaUnavailable() {
        ListTopicsResult res = mock(ListTopicsResult.class);
        when(res.names()).thenReturn(fallo(new TimeoutException("sin brokers")));
        when(admin.listTopics()).thenReturn(res);

        assertThatThrownBy(() -> service.listarTopics()).isInstanceOf(KafkaUnavailableException.class);
    }
}
