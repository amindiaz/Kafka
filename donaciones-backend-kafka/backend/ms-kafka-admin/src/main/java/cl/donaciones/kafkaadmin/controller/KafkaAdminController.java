package cl.donaciones.kafkaadmin.controller;

import cl.donaciones.kafkaadmin.dto.KafkaAdminDTOs.*;
import cl.donaciones.kafkaadmin.service.KafkaAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API REST de administración de Kafka (solo rol ADMIN).
 *
 *   GET    /api/kafka-admin/topics                    lista los tópicos
 *   GET    /api/kafka-admin/topics/{name}             detalle: particiones, líder, réplicas, ISR y configuraciones
 *   POST   /api/kafka-admin/topics                    crea un tópico (particiones, réplicas, configuraciones)
 *   PUT    /api/kafka-admin/topics/{name}/partitions  aumenta las particiones
 *   PUT    /api/kafka-admin/topics/{name}/config      modifica configuraciones (retention.ms, ...)
 *   DELETE /api/kafka-admin/topics/{name}             elimina el tópico
 */
@RestController
@RequestMapping("/api/kafka-admin/topics")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class KafkaAdminController {

    private final KafkaAdminService service;

    @GetMapping
    public List<TopicSummary> listar() {
        return service.listarTopics();
    }

    @GetMapping("/{name}")
    public TopicDetail obtener(@PathVariable String name) {
        return service.obtenerTopic(name);
    }

    @PostMapping
    public ResponseEntity<OperationResponse> crear(@Valid @RequestBody TopicRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.crearTopic(request));
    }

    @PutMapping("/{name}/partitions")
    public OperationResponse aumentarParticiones(@PathVariable String name,
                                                 @Valid @RequestBody PartitionsRequest request) {
        return service.aumentarParticiones(name, request.getPartitions());
    }

    @PutMapping("/{name}/config")
    public OperationResponse modificarConfig(@PathVariable String name,
                                             @Valid @RequestBody ConfigRequest request) {
        return service.modificarConfig(name, request.getConfigs());
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<Void> eliminar(@PathVariable String name) {
        service.eliminarTopic(name);
        return ResponseEntity.noContent().build();
    }
}
