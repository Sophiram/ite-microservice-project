package kh.edu.istad.platform.order.domain.usecase;


import kh.edu.istad.common.domain.valueobject.CustomerId;
import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.platform.order.domain.query.dto.OrderDetailResult;
import kh.edu.istad.platform.order.domain.query.dto.OrderSummaryResult;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class QueryOrderUseCase {
    private final OrderRepository orderRepository;


    Mono<OrderSummaryResult> execute(UUID orderId){
        return orderRepository.findById(
                new OrderId(orderId)
        ).map(OrderSummaryResult::from);
    }

    public Mono<OrderSummaryResult> executeForCustomer(
            UUID orderId,
            UUID customerId
    ) {
        if (customerId == null) {
            return Mono.empty();
        }

        return orderRepository.findById(new OrderId(orderId))
                .filter(order ->
                        order.getCustomerId() != null &&
                                customerId.equals(order.getCustomerId().value())
                )
                .map(OrderSummaryResult::from);
    }

    public Flux<OrderSummaryResult> findAllForCustomer(UUID customerId) {
        if (customerId == null) {
            return Flux.empty();
        }
        return orderRepository.findByCustomerId(new CustomerId(customerId))
                .map(OrderSummaryResult::from);
    }

    public Mono<OrderDetailResult> findDetailForCustomer(UUID orderId, UUID customerId) {
        if (customerId == null) {
            return Mono.empty();
        }
        return orderRepository.findById(new OrderId(orderId))
                .filter(order ->
                        order.getCustomerId() != null &&
                                customerId.equals(order.getCustomerId().value())
                )
                .map(OrderDetailResult::from);
    }
}
