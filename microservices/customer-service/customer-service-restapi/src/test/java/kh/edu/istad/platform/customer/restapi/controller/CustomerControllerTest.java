package kh.edu.istad.platform.customer.restapi.controller;

import kh.edu.istad.platform.customer.domain.dto.CustomerResult;
import kh.edu.istad.platform.customer.domain.dto.InitiateCustomerCommand;
import kh.edu.istad.platform.customer.domain.dto.InitiateCustomerResult;
import kh.edu.istad.platform.customer.domain.usecase.InitiateCustomerUseCase;
import kh.edu.istad.platform.customer.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.customer.restapi.config.SecurityConfig;
import kh.edu.istad.platform.customer.restapi.mapper.CustomerWebMapperImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.config.EnableWebFlux;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.mockito.Mockito.*;

class CustomerControllerTest {
    @Configuration
    @EnableWebFlux
    static class WebConfig { }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final QueryCustomerUseCase query = mock(QueryCustomerUseCase.class);
    private final InitiateCustomerUseCase initiate = mock(InitiateCustomerUseCase.class);
    private final ReactiveJwtDecoder decoder = mock(ReactiveJwtDecoder.class);
    private final UUID iamId = UUID.randomUUID();
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        context.register(WebConfig.class, SecurityConfig.class);
        context.registerBean(ReactiveJwtDecoder.class, () -> decoder);
        context.registerBean(CustomerController.class, () -> new CustomerController(
                initiate, query, null, null, null, null, null, new CustomerWebMapperImpl()));
        context.refresh();
        client = WebTestClient.bindToApplicationContext(context).build();
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void meRequiresScopeAndValidIdentity() {
        client.get().uri("/api/customers/me").exchange().expectStatus().isUnauthorized();
        identity(iamId.toString(), "unrelated");
        getMe().expectStatus().isForbidden();
        identity("invalid", "customer.read");
        getMe().expectStatus().isUnauthorized();
        verifyNoInteractions(query);
    }

    @Test
    void rejectsShortenedSubjectOrMissingUsernameBeforeLookup() {
        identity("1-1-1-1-1", "customer.read");
        getMe().expectStatus().isUnauthorized();
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none").subject(iamId.toString())
                .claim("scope", "customer.read").build();
        when(decoder.decode("synthetic")).thenReturn(Mono.just(jwt));
        getMe().expectStatus().isUnauthorized();
        verifyNoInteractions(query);
    }

    @Test
    void meLooksUpVerifiedSubject() {
        identity(iamId.toString(), "customer.read");
        var id = UUID.randomUUID();
        when(query.findByIamUserId(iamId)).thenReturn(Mono.just(
                new CustomerResult(id, "sample", "Test", "User", null, null, null, null)));
        getMe().expectStatus().isOk().expectBody().jsonPath("$.customerId").isEqualTo(id.toString());
        verify(query).findByIamUserId(iamId);
    }

    @Test
    void creationChecksUsernameAndMapsVerifiedIdentity() {
        identity(iamId.toString(), "customer.read");
        create("other").expectStatus().isBadRequest();
        verifyNoInteractions(initiate);
        var command = new InitiateCustomerCommand("sample", "Test", "User", "user@example.invalid", "000", iamId);
        when(initiate.execute(command)).thenReturn(Mono.just(new InitiateCustomerResult(
                UUID.randomUUID(), "sample", "Test", "User", "user@example.invalid", "000")));
        create("sample").expectStatus().isCreated().expectBody().jsonPath("$.username").isEqualTo("sample");
        verify(initiate).execute(command);
    }

    private void identity(String subject, String scope) {
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none").subject(subject)
                .claim("preferred_username", "sample").claim("scope", scope).build();
        when(decoder.decode("synthetic")).thenReturn(Mono.just(jwt));
    }

    private WebTestClient.ResponseSpec getMe() {
        return client.get().uri("/api/customers/me").headers(h -> h.setBearerAuth("synthetic")).exchange();
    }

    private WebTestClient.ResponseSpec create(String username) {
        return client.post().uri("/api/customers").headers(h -> h.setBearerAuth("synthetic"))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"username":"%s","familyName":"Test","givenName":"User",
                         "email":"user@example.invalid","phoneNumber":"000"}
                        """.formatted(username))
                .exchange();
    }
}
