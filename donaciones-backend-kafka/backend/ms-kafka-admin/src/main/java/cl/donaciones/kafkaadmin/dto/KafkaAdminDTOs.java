package cl.donaciones.kafkaadmin.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

public final class KafkaAdminDTOs {

    private KafkaAdminDTOs() {}

    /** Crea un tópico. {@code configs} acepta cualquier config de tópico (retention.ms, cleanup.policy, ...). */
    @Data @NoArgsConstructor
    public static class TopicRequest {
        @NotBlank private String name;
        @Min(1) private int partitions = 3;
        @Min(1) private short replicationFactor = 3;
        private Map<String, String> configs = Map.of();
    }

    /** Nuevo total de particiones: Kafka solo permite aumentarlas. */
    @Data @NoArgsConstructor
    public static class PartitionsRequest {
        @Min(1) private int partitions;
    }

    /** Configuraciones a fijar en un tópico existente (se modifican solo las enviadas). */
    @Data @NoArgsConstructor
    public static class ConfigRequest {
        @NotEmpty private Map<String, String> configs;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class TopicSummary {
        private String name;
        private int partitions;
        private int replicationFactor;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class TopicDetail {
        private String name;
        private int partitions;
        private int replicationFactor;
        private List<PartitionInfo> partitionDetails;
        private Map<String, String> configs;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class PartitionInfo {
        private int partition;
        private int leader;
        private List<Integer> replicas;
        private List<Integer> isr;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class OperationResponse {
        private String action;
        private String resource;
        private String message;
    }
}
