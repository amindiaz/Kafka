package cl.donaciones.kafkaadmin.exception;

public class KafkaUnavailableException extends RuntimeException {
    public KafkaUnavailableException(String message) {
        super(message);
    }
}
