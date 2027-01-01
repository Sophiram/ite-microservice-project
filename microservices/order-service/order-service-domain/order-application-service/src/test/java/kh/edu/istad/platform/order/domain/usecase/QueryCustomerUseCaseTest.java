package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import kh.edu.istad.platform.order.domain.port.output.client.CustomerServiceClient;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import static org.mockito.Mockito.*;

class QueryCustomerUseCaseTest {
    @Test
    void propagatesEmptyResultsAndDownstreamFailures() {
        var client = mock(CustomerServiceClient.class);
        var query = new QueryCustomerUseCase(client);
        var failure = new IllegalStateException("unavailable");
        when(client.getAllCustomers()).thenReturn(Flux.<QueryCustomerResult>empty()).thenReturn(Flux.error(failure));
        StepVerifier.create(query.findAll()).verifyComplete();
        StepVerifier.create(query.findAll()).expectErrorMatches(error -> error == failure).verify();
    }
}
