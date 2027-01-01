package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.query.dto.OrderSummaryResult;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class PayOrderUseCase {
    private final OrderRepository orderRepository;

    /**
     * Transitions a pending order to PAID and persists it; already-paid orders return idempotently.
     */
    public Mono<OrderSummaryResult> execute(UUID orderId) {
        return apply(orderId, null, null);
    }

    public Mono<OrderSummaryResult> confirm(UUID orderId, long amountMinor, String currency) {
        if (amountMinor <= 0 || !"USD".equals(currency)) {
            return Mono.error(new IllegalArgumentException("Unsupported payment amount or currency"));
        }
        return apply(orderId, java.math.BigDecimal.valueOf(amountMinor, 2), currency);
    }

    private Mono<OrderSummaryResult> apply(UUID orderId, java.math.BigDecimal amount, String currency) {
        return orderRepository.findById(new OrderId(orderId))
                .flatMap(order -> {
                    if (amount != null && (!currency.equals(order.getCurrency())
                            || amount.compareTo(order.getPrice().amount()) != 0)) {
                        return Mono.error(new IllegalArgumentException("Payment quote mismatch"));
                    }
                    if (order.getOrderStatus() == OrderStatus.PAID) {
                        return Mono.just(OrderSummaryResult.from(order));
                    }
                    order.pay();
                    return orderRepository.save(order).map(OrderSummaryResult::from);
                });
    }
}
