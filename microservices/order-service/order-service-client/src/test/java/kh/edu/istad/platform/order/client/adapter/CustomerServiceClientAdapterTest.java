package kh.edu.istad.platform.order.client.adapter;

import kh.edu.istad.platform.order.client.config.ClientConfig;
import kh.edu.istad.platform.order.client.httpclient.CustomerHttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerServiceClientAdapterTest {
    private final CustomerHttpClient serviceClient = mock(CustomerHttpClient.class);

    private WebClient.Builder identityBuilder(String url) {
        var config = new ClientConfig();
        ReflectionTestUtils.setField(config, "customerServiceBaseUrl", url);
        return config.customerIdentityBuilder();
    }

    @Test
    void currentCustomerUsesCallerTokenAndMeEndpoint() {
        var id = UUID.randomUUID();
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none").subject(UUID.randomUUID().toString()).build();
        var builder = identityBuilder("https://customer.invalid")
                .exchangeFunction(request -> {
                    assertEquals("https://customer.invalid/api/customers/me", request.url().toString());
                    assertNull(request.url().getQuery());
                    assertEquals(List.of("Bearer synthetic"), request.headers().get(HttpHeaders.AUTHORIZATION));
                    return Mono.just(ClientResponse.create(HttpStatus.OK)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body("""
                                    {"customerId":"%s","username":"alpha","status":"ACTIVE","segment":"SILVER"}
                                    """.formatted(id)).build());
                });
        var adapter = new CustomerServiceClientAdapter(serviceClient, builder);
        StepVerifier.create(adapter.getCurrentCustomer().contextWrite(
                        ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, List.of()))))
                .assertNext(profile -> assertEquals(id, profile.customerId()))
                .verifyComplete();
        verifyNoInteractions(serviceClient);
    }

    @Test
    void deniedLookupNeverRetriesWithServiceCredentials() {
        var builder = identityBuilder("lb://customer-service")
                .exchangeFunction(request -> {
                    assertEquals("http://customer-service/api/customers/me", request.url().toString());
                    return Mono.just(ClientResponse.create(HttpStatus.FORBIDDEN).build());
                });
        StepVerifier.create(new CustomerServiceClientAdapter(serviceClient, builder).getCurrentCustomer())
                .verifyComplete();
        verifyNoInteractions(serviceClient);
    }
}
