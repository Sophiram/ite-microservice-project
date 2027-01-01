package kh.edu.istad.platform.order.client.adapter;

import kh.edu.istad.platform.order.client.DownStreamServiceException;
import kh.edu.istad.platform.order.client.httpclient.CustomerHttpClient;
import kh.edu.istad.platform.order.domain.query.dto.CustomerIdentityResult;
import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import kh.edu.istad.platform.order.domain.port.output.client.CustomerServiceClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Component
public class CustomerServiceClientAdapter implements CustomerServiceClient {
    private final CustomerHttpClient customerHttpClient;
    private final WebClient customerIdentity;

    public CustomerServiceClientAdapter(CustomerHttpClient customerHttpClient,
            @Qualifier("customerIdentityBuilder") WebClient.Builder customerIdentityBuilder) {
        this.customerHttpClient = customerHttpClient;
        this.customerIdentity = customerIdentityBuilder.build();
    }

    @Override
    public Mono<CustomerIdentityResult> getCurrentCustomer() {
        return customerIdentity.get().uri("/api/customers/me")
                .retrieve()
                .bodyToMono(CustomerIdentityResult.class)
                .onErrorResume(WebClientResponseException.class, error -> switch (error.getStatusCode().value()) {
                    case 401, 403, 404 -> Mono.empty();
                    default -> Mono.error(new DownStreamServiceException(
                            "Unable to resolve customer identity", "customer-service"));
                });
    }

    @Override
    public Flux<QueryCustomerResult> getAllCustomers() {
        return customerHttpClient.queryCustomer();
    }

    @Override
    public Mono<CustomerIdentityResult> getCustomerByUsername(String username) {
        return customerHttpClient.getCustomerByUsername(username);
    }


}
