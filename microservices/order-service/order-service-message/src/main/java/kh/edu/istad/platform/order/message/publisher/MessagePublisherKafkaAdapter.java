package kh.edu.istad.platform.order.message.publisher;

import kh.edu.istad.platform.order.domain.port.output.message.MessagePublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class MessagePublisherKafkaAdapter implements MessagePublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Override
    public void publish(String message) {
        // TODO: Publish message to Kafka cluster
        String key = UUID.randomUUID().toString();
        log.info("Publishing message to Kafka cluster: {} with key: {}", message, key);
        kafkaTemplate.send("order-message-event", key, message);
    }

}
