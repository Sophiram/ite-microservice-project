package kh.edu.istad.platform.order.domain.command.create;

import kh.edu.istad.common.domain.valueobject.BusinessId;
import kh.edu.istad.common.domain.valueobject.Money;
import kh.edu.istad.common.domain.valueobject.ProductId;
import kh.edu.istad.platform.order.domain.entity.Business;
import kh.edu.istad.platform.order.domain.entity.Customer;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.entity.Product;
import kh.edu.istad.platform.order.domain.event.OrderCreatedEvent;
import kh.edu.istad.platform.order.domain.exception.OrderDomainException;
import kh.edu.istad.platform.order.domain.mapper.OrderDomainMapper;
import kh.edu.istad.platform.order.domain.port.output.repository.BusinessRepository;
import kh.edu.istad.platform.order.domain.port.output.repository.CustomerRepository;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import kh.edu.istad.platform.order.domain.service.OrderDomainService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class CreateOrderHelper {

    private final CustomerRepository customerRepository;
    private final BusinessRepository businessRepository;
    private final OrderRepository orderRepository;
    private final OrderDomainMapper orderDomainMapper;
    private final OrderDomainService orderDomainService;

    @Transactional
    public Mono<OrderCreatedEvent> persistOrder(CreateOrderCommand createOrderCommand){
        // 1. Validate Customer (check in database)
        // 2. Validate business with product
        // 3. Process order domain logic
        // 4. Persist order into database
        return checkCustomer(createOrderCommand.customerId())
                .flatMap(customer -> checkBusiness(createOrderCommand))
                .map(business -> {
                    Order order = orderDomainMapper.toDomain(createOrderCommand);
                    return orderDomainService.validateAndInitiateOrder(order, business);
                });
    }

    private Mono<Customer> checkCustomer(UUID customerId){
        return customerRepository.findCustomer(customerId)
                .switchIfEmpty(Mono.error(new OrderDomainException("Customer has not found")));
    }
    private Mono<Business> checkBusiness(CreateOrderCommand createOrderCommand) {
        return businessRepository.findBusiness(orderDomainMapper.toBusiness(createOrderCommand))
                .switchIfEmpty(Mono.error(new OrderDomainException("Business has not found")));
    }
}
