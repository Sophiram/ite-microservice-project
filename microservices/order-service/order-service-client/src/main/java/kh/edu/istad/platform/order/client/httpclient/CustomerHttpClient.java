package kh.edu.istad.platform.order.client.httpclient;

import kh.edu.istad.platform.order.domain.query.dto.CustomerIdentityResult;
import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@HttpExchange("api/customers")
public interface CustomerHttpClient {
    @GetExchange
    Flux<QueryCustomerResult> queryCustomer();

    @GetExchange("/{id}")
    Mono<QueryCustomerResult> getCustomerById(@PathVariable String id);

    @PostExchange
    Mono<Void> createCustomer(@RequestBody QueryCustomerResult request);

    @GetExchange("/search")
    Mono<CustomerIdentityResult> getCustomerByUsername(
            @RequestParam("username") String username
    );
}
