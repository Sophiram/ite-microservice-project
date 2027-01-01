package kh.edu.istad.platform.order.restapi.store;

import kh.edu.istad.common.domain.valueobject.OrderStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StoreEventsTest {
    @Test
    void replayAndConflictChecksUseKafkaRecordsAndTheOrderAggregate() {
        String pass = UUID.randomUUID().toString();
        var store = new StoreFixture(pass, UUID.randomUUID().toString());
        var login = store.authenticate(new StoreFixture.Login("sora", pass));
        UUID customer = store.profile(login.subject()).customerId();
        var product = store.catalog.findAll().getFirst();
        var cart = new StoreFixture.Cart(List.of(new StoreFixture.Line(product.id(), 1)));
        UUID order = store.place(customer, cart).orderId();
        var payment = UUID.randomUUID();
        var events = store.events;
        for (String status : List.of("FAILED", "EXPIRED", "CANCELLED")) {
            var event = new StoreEvents.Event(UUID.randomUUID(), order, 850, "USD", status, null);
            events.publish(event);
            events.publish(event);
            assertEquals(status, store.receipt(customer, order).lastPayment());
            assertEquals(OrderStatus.PENDING, store.receipt(customer, order).orderStatus());
        }
        for (var event : List.of(
                new StoreEvents.Event(payment, UUID.randomUUID(), 850, "USD", "PAID", "a"),
                new StoreEvents.Event(payment, order, 1, "USD", "PAID", "a"),
                new StoreEvents.Event(payment, order, 850, "KHR", "PAID", "a"),
                new StoreEvents.Event(payment, order, 850, "USD", "UNKNOWN", "a"))) {
            assertThrows(IllegalArgumentException.class, () -> events.publish(event));
        }
        var success = new StoreEvents.Event(payment, order, 850, "USD", "PAID", "a");
        events.publish(success);
        events.publish(success);
        assertEquals(OrderStatus.PAID, store.receipt(customer, order).orderStatus());
        assertThrows(IllegalStateException.class, () -> events.publish(
                new StoreEvents.Event(payment, order, 850, "USD", "FAILED", null)));
        UUID second = store.place(customer, cart).orderId();
        assertThrows(IllegalStateException.class, () -> events.publish(
                new StoreEvents.Event(UUID.randomUUID(), second, 850, "USD", "PAID", "a")));
        assertEquals(OrderStatus.PENDING, store.receipt(customer, second).orderStatus());
    }
}
