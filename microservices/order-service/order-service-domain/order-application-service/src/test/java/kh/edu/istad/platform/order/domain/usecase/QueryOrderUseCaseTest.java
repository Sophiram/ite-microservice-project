package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.common.domain.valueobject.Money;
import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueryOrderUseCaseTest {

    @Mock
    private OrderRepository orderRepository;

    @Test
    void findOrderSuccessfully() {

        UUID orderId = UUID.randomUUID();

        Order order = Order.Builder.builder()
                .id(new OrderId(orderId))
                .price(new Money(new BigDecimal("50.00")))
                .currency("USD")
                .orderStatus(OrderStatus.PENDING)
                .build();

        when(orderRepository.findById(any(OrderId.class)))
                .thenReturn(Mono.just(order));

        QueryOrderUseCase useCase =
                new QueryOrderUseCase(orderRepository);

        StepVerifier.create(useCase.execute(orderId))

                .assertNext(result -> {
                    assertEquals(orderId, result.orderId());
                    assertEquals(
                            new BigDecimal("50.00"),
                            result.totalAmount()
                    );
                    assertEquals("USD", result.currency());
                    assertEquals(
                            OrderStatus.PENDING,
                            result.orderStatus()
                    );
                })

                .verifyComplete();
    }

    @Test
    void orderNotFound() {

        when(orderRepository.findById(any(OrderId.class)))
                .thenReturn(Mono.empty());

        QueryOrderUseCase useCase =
                new QueryOrderUseCase(orderRepository);

        StepVerifier.create(useCase.execute(UUID.randomUUID()))
                .verifyComplete();
    }
}