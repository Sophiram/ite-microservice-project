package kh.edu.istad.platform.order.restapi.controller;

import kh.edu.istad.platform.order.domain.query.QueryCustomerResult;
import kh.edu.istad.platform.order.domain.port.output.client.CustomerServiceClient;
import kh.edu.istad.platform.order.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.restapi.config.ServicePropConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WebFluxControllerTest {
    private final CustomerServiceClient customers = mock(CustomerServiceClient.class);
    private final WebFluxController controller = new WebFluxController(
            new QueryCustomerUseCase(customers), new ServicePropConfig());

    @Test
    void customerQueryPreservesDownstreamOrder() {
        var first = new QueryCustomerResult("first", "first@example.invalid");
        var second = new QueryCustomerResult("second", "second@example.invalid");
        when(customers.getAllCustomers()).thenReturn(Flux.just(first, second));
        assertEquals(List.of(first, second), controller.getAllCustomers().collectList().block());
        verify(customers).getAllCustomers();
    }

    @Test
    void jwtEndpointRequiresSubject() {
        var error = assertThrows(ResponseStatusException.class, () -> controller.getJwt(null).block());
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatusCode());
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none").subject("sample").build();
        assertEquals("sample", controller.getJwt(jwt).block().get("subject"));
    }
}
