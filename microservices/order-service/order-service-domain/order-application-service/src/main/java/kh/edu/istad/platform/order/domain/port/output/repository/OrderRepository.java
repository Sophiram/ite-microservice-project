package kh.edu.istad.platform.order.domain.port.output.repository;

import kh.edu.istad.common.domain.valueobject.CustomerId;
import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.platform.order.domain.entity.Order;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface OrderRepository {
    Mono<Order> save(Order order);


    Flux<Order> findAll();

    default Flux<Order> findByCustomerId(CustomerId customerId) {
        if (customerId == null || customerId.value() == null) {
            return Flux.empty();
        }
        return findAll().filter(order ->
                order.getCustomerId() != null && customerId.value().equals(order.getCustomerId().value()));
    }

    Mono<Order> findById(OrderId orderId);

    Mono<Void> deleteById(OrderId orderId);

    Flux<Order> query();

}

