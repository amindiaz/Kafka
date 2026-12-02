package cl.donaciones.kafkaadmin.service;

import cl.donaciones.kafkaadmin.dto.KafkaAdminDTOs.*;

import java.util.List;
import java.util.Map;

public interface KafkaAdminService {

    List<TopicSummary> listarTopics();

    TopicDetail obtenerTopic(String name);

    OperationResponse crearTopic(TopicRequest request);

    OperationResponse aumentarParticiones(String name, int partitions);

    OperationResponse modificarConfig(String name, Map<String, String> configs);

    void eliminarTopic(String name);
}
