package kh.edu.istad.platform.order.domain.port.output.client;

import kh.edu.istad.platform.order.domain.query.dto.CustomerIdentityResult;
import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface CustomerServiceClient {
    Mono<CustomerIdentityResult> getCurrentCustomer();

    Flux<QueryCustomerResult> getAllCustomers();

    Mono<CustomerIdentityResult> getCustomerByUsername(String username);

}
