package kh.edu.istad.platform.order;

import kh.edu.istad.platform.order.domain.usecase.PayOrderUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

@Component
public class PaymentCompletedListener {
    private final PayOrderUseCase orders;
    private final byte[] key;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public PaymentCompletedListener(PayOrderUseCase orders, @Value("${payment.event-key:}") String key) {
        this.orders = orders;
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    @KafkaListener(topics = "payment.completed.sandbox", groupId = "order-sandbox-v1",
            autoStartup = "#{environment.getProperty('payment.sandbox-events', T(java.lang.Boolean), false)}",
            properties = {"value.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                          "auto.offset.reset=earliest"})
    public void receive(ConsumerRecord<String,String> message) throws Exception {
        var signature = message.headers().lastHeader("payment-signature");
        if (signature == null || key.length < 32) throw new SecurityException("Missing payment authentication");
        var mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        if (!MessageDigest.isEqual(signature.value(), mac.doFinal(message.value().getBytes(StandardCharsets.UTF_8)))) {
            throw new SecurityException("Invalid payment signature");
        }
        var event = mapper.readValue(message.value(), Receipt.class);
        if (!"payment.completed".equals(event.type())
                || !Set.of("stripe_sandbox", "bakong_khqr").contains(event.source())
                || !event.orderId().toString().equals(message.key()) || event.paymentId() == null) {
            throw new IllegalArgumentException("Invalid receipt");
        }
        orders.confirm(event.orderId(),event.amountMinor(),event.currency())
                .blockOptional(Duration.ofSeconds(15)).orElseThrow();
    }

    public record Receipt(String type, String source, UUID paymentId, UUID orderId, long amountMinor, String currency) {}
}
