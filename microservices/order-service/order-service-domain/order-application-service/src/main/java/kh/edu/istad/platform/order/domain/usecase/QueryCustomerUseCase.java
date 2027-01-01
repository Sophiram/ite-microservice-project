package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.platform.order.domain.query.dto.CustomerIdentityResult;
import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import kh.edu.istad.platform.order.domain.port.output.client.CustomerServiceClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class QueryCustomerUseCase {
    private final CustomerServiceClient customerServiceClient;

    public Mono<UUID> currentCustomerId() {
        return customerServiceClient.getCurrentCustomer()
                .filter(customer -> "ACTIVE".equals(customer.status()) && customer.customerId() != null)
                .map(CustomerIdentityResult::customerId);
    }

    public Flux<QueryCustomerResult> findAll() {
        return customerServiceClient.getAllCustomers();
    }
}
