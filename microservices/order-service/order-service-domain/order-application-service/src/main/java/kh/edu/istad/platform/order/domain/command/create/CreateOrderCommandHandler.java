package kh.edu.istad.platform.order.domain.command.create;

import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.event.OrderCreatedEvent;
import kh.edu.istad.platform.order.domain.mapper.OrderDomainMapper;
import kh.edu.istad.platform.order.domain.query.dto.CreateOrderResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@Slf4j
@RequiredArgsConstructor
public class CreateOrderCommandHandler {
//    private final BusinessRepository businessRepository;
    private final CreateOrderHelper createOrderHelper;
    private final OrderDomainMapper orderDomainMapper;
    public Mono<CreateOrderResult> handle(CreateOrderCommand createOrderCommand){
        log.info("Received CreateOrderCommand {}", createOrderCommand);
        return createOrderHelper
                .persistOrder(createOrderCommand)
                // publish the event to kafka
                .flatMap(this::publishOrderCreatedEvent)
                .map(orderDomainMapper::toResult);
    }

    private Mono<Order> publishOrderCreatedEvent(OrderCreatedEvent orderCreatedEvent){
        // publish the event to kafka
        return Mono.empty();
    }
}
