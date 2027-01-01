package kh.edu.istad.notification.service.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class MessageEventListener {

    @KafkaListener(topics = "payment.completed.sandbox", groupId = "notification-sandbox-v1",
            autoStartup = "#{environment.getProperty('payment.sandbox-events', T(java.lang.Boolean), false)}", properties = "auto.offset.reset=earliest")
    public void sandboxReceipt(org.apache.kafka.clients.consumer.ConsumerRecord<String, String> event) {
        log.info("Payment confirmation notification: orderId={} payload={}", event.key(), event.value());
    }

    @KafkaListener(
            topics = "order-message-event",
            groupId = "${spring.application.name}"
    )
    public void listen(String message){
        log.info("Received message: {}", message);
        // Send call notification
        // channel: SMS, Email, Slack, Telegram
    }
}
