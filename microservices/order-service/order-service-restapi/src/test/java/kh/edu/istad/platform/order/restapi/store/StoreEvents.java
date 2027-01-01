package kh.edu.istad.platform.order.restapi.store;

import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.entity.Order;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.*;

/** No bootstrap servers. Replay the serialized record from the Kafka test producer locally. */
final class StoreEvents {
    record Event(UUID paymentId, UUID orderId, long amountMinor, String currency, String status, String reference) {}

    private final MockProducer<String, String> producer =
            new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
    private final JsonMapper mapper = new JsonMapper();
    private final Map<UUID, Order> orders;
    private final Map<UUID, Event> receipts = new HashMap<>();
    private final Map<UUID, String> statuses = new HashMap<>();

    StoreEvents(Map<UUID, Order> orders) {
        this.orders = orders;
    }

    String lastStatus(UUID orderId) {
        return statuses.get(orderId);
    }

    synchronized void publish(Event event) {
        if (event.orderId() == null) throw new IllegalArgumentException();
        producer.send(new ProducerRecord<>("local.payment.result", event.orderId().toString(),
                mapper.writeValueAsString(event)));
        consume(producer.history().getLast());
        producer.clear();
    }

    void consume(ProducerRecord<String, String> record) {
        Event event = mapper.readValue(record.value(), Event.class);
        Order order = orders.get(event.orderId());
        if (order == null || !event.orderId().toString().equals(record.key()) || event.paymentId() == null ||
                !order.getCurrency().equals(event.currency()) ||
                order.getPrice().amount().compareTo(BigDecimal.valueOf(event.amountMinor(), 2)) != 0 ||
                event.status() == null || !Set.of("PAID", "FAILED", "EXPIRED", "CANCELLED").contains(event.status()))
            throw new IllegalArgumentException();
        Event existing = receipts.get(event.paymentId());
        if (event.equals(existing)) return;
        if (existing != null || order.getOrderStatus() != OrderStatus.PENDING) throw new IllegalStateException();
        if ("PAID".equals(event.status())) {
            if (event.reference() == null || event.reference().isBlank() ||
                    receipts.values().stream().anyMatch(e -> event.reference().equals(e.reference())))
                throw new IllegalStateException();
            order.pay();
        }
        receipts.put(event.paymentId(), event);
        statuses.put(event.orderId(), event.status());
    }
}
