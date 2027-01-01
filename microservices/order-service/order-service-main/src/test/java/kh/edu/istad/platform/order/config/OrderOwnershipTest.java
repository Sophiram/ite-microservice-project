package kh.edu.istad.platform.order.config;

import kh.edu.istad.common.domain.valueobject.CustomerId;
import kh.edu.istad.common.domain.valueobject.Money;
import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.query.dto.CustomerIdentityResult;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import kh.edu.istad.platform.order.domain.port.output.client.CustomerServiceClient;
import kh.edu.istad.platform.order.domain.port.output.message.OrderEventPublisher;
import kh.edu.istad.platform.order.domain.service.OrderDomainServiceImpl;
import kh.edu.istad.platform.order.domain.usecase.InitialOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.ValidateOrderPriceUseCase;
import kh.edu.istad.platform.order.restapi.controller.OrderController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.config.EnableWebFlux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.Mockito.*;

class OrderOwnershipTest {
    @Configuration
    @EnableWebFlux
    static class WebConfig {
        @Bean
        ReactiveClientRegistrationRepository registrations() {
            var registration = ClientRegistration.withRegistrationId("synthetic")
                    .clientId("test").clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .authorizationUri("https://example.invalid/authorize").tokenUri("https://example.invalid/token")
                    .redirectUri("https://example.invalid/callback").build();
            return new InMemoryReactiveClientRegistrationRepository(registration);
        }
    }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final OrderRepository orders = mock(OrderRepository.class);
    private final CustomerServiceClient customers = mock(CustomerServiceClient.class);
    private final OrderEventPublisher events = mock(OrderEventPublisher.class);
    private final ValidateOrderPriceUseCase prices = mock(ValidateOrderPriceUseCase.class);
    private final UUID owner = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        context.register(WebConfig.class, SecurityConfig.class);
        context.registerBean(ReactiveJwtDecoder.class, () -> token -> Mono.just(Jwt.withTokenValue(token)
                .header("alg", "none").subject(UUID.randomUUID().toString())
                .claim("scope", token.equals("scoped") ? "orders.read customer.read" : "customer.read").build()));
        context.registerBean(OrderController.class, () -> new OrderController(
                new InitialOrderUseCase(new OrderDomainServiceImpl(), orders, events, prices),
                new QueryOrderUseCase(orders), new QueryCustomerUseCase(customers)));
        context.refresh();
        client = WebTestClient.bindToApplicationContext(context).build();
        when(customers.getCurrentCustomer()).thenReturn(Mono.just(new CustomerIdentityResult(owner, "alpha", "ACTIVE")));
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void unauthenticatedAndUnscopedReadsStopAtSecurityFilter() {
        client.get().uri("/api/orders/" + orderId).exchange().expectStatus().isUnauthorized();
        client.post().uri("/api/orders").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/orders/" + orderId).headers(h -> h.setBearerAuth("unscoped"))
                .exchange().expectStatus().isForbidden();
        verifyNoInteractions(customers, orders);
    }

    @Test
    void foreignAndMissingOrdersAreIndistinguishable() {
        when(orders.findById(any())).thenReturn(Mono.just(order(UUID.randomUUID())))
                .thenReturn(Mono.empty()).thenReturn(Mono.just(order(owner)));
        get().expectStatus().isNotFound();
        get().expectStatus().isNotFound();
        get().expectStatus().isOk().expectBody().jsonPath("$.orderId").isEqualTo(orderId.toString());
    }

    @Test
    void missingOrInactiveProfileDeniesAccessBeforeOrderLookup() {
        when(customers.getCurrentCustomer()).thenReturn(Mono.empty())
                .thenReturn(Mono.just(new CustomerIdentityResult(owner, "alpha", "INACTIVE")));
        get().expectStatus().isForbidden();
        create(owner).expectStatus().isForbidden();
        verifyNoInteractions(orders, prices, events);
    }

    @Test
    void conflictingOwnerCannotCreateOrder() {
        create(UUID.randomUUID()).expectStatus().isForbidden();
        verifyNoInteractions(prices, orders, events);
    }

    @Test
    void omittedCustomerIdUsesResolvedOwnerAndStillChecksPrice() {
        when(prices.execute(any())).thenReturn(Mono.empty());
        when(orders.save(any())).thenAnswer(call -> Mono.just(call.<Order>getArgument(0)));
        when(events.publishOrderCreated(any())).thenReturn(Mono.empty());
        create(null).expectStatus().isCreated();
        verify(prices).execute(argThat(command -> owner.equals(command.customerId())));
        verify(orders).save(argThat(order -> owner.equals(order.getCustomerId().value())));
        verify(events).publishOrderCreated(any());
    }

    private Order order(UUID customerId) {
        return Order.Builder.builder().id(new OrderId(orderId)).customerId(new CustomerId(customerId))
                .price(new Money(BigDecimal.TEN)).currency("USD").orderStatus(OrderStatus.PENDING).build();
    }

    private WebTestClient.ResponseSpec get() {
        return client.get().uri("/api/orders/" + orderId).headers(h -> h.setBearerAuth("scoped")).exchange();
    }

    private WebTestClient.ResponseSpec create(UUID customerId) {
        return client.post().uri("/api/orders").headers(h -> h.setBearerAuth("scoped"))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {%s "businessId":"%s","price":10.00,
                         "deliveryAddress":{"street":"Test","postalCode":"00000","city":"Test"},
                         "items":[{"productId":"%s","quantity":1,"price":10.00,"subTotal":10.00}]}
                        """.formatted(customerId == null ? "" : "\"customerId\":\"" + customerId + "\",",
                                UUID.randomUUID(), UUID.randomUUID()))
                .exchange();
    }
}
