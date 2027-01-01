package kh.edu.istad.platform.order.restapi.controller;

import kh.edu.istad.platform.order.domain.command.create.InitialOrderCommand;
import kh.edu.istad.platform.order.domain.query.dto.InitialOrderResult;
import kh.edu.istad.platform.order.domain.query.dto.OrderDetailResult;
import kh.edu.istad.platform.order.domain.query.dto.OrderSummaryResult;
import kh.edu.istad.platform.order.domain.usecase.InitialOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryOrderUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final InitialOrderUseCase initialOrderUseCase;
    private final QueryOrderUseCase queryOrderUseCase;
    private final QueryCustomerUseCase queryCustomerUseCase;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<InitialOrderResult> initiateOrder(
            @RequestBody InitialOrderCommand command
    ) {
        return queryCustomerUseCase.currentCustomerId()
                .flatMap(customerId -> initialOrderUseCase.executeForCustomer(command, customerId))
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN)));
    }

    @GetMapping
    public Flux<OrderSummaryResult> getOrders() {
        return queryCustomerUseCase.currentCustomerId()
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN)))
                .flatMapMany(queryOrderUseCase::findAllForCustomer);
    }

    @GetMapping("/{orderId}")
    public Mono<ResponseEntity<OrderSummaryResult>> getOrder(
            @PathVariable UUID orderId
    ) {
        return queryCustomerUseCase.currentCustomerId()
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN)))
                .flatMap(customerId -> queryOrderUseCase.executeForCustomer(orderId, customerId))
                .map(ResponseEntity::ok)
                .defaultIfEmpty(
                        ResponseEntity.notFound().build()
                );
    }

    @GetMapping("/{orderId}/details")
    public Mono<ResponseEntity<OrderDetailResult>> getOrderDetails(
            @PathVariable UUID orderId
    ) {
        return queryCustomerUseCase.currentCustomerId()
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.FORBIDDEN)))
                .flatMap(customerId -> queryOrderUseCase.findDetailForCustomer(orderId, customerId))
                .map(ResponseEntity::ok)
                .defaultIfEmpty(
                        ResponseEntity.notFound().build()
                );
    }
}
