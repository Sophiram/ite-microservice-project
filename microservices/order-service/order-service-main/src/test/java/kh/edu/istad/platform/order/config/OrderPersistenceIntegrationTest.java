package kh.edu.istad.platform.order.config;

import io.r2dbc.spi.ConnectionFactories;
import io.r2dbc.spi.ConnectionFactoryOptions;
import kh.edu.istad.common.domain.valueobject.BusinessId;
import kh.edu.istad.common.domain.valueobject.Money;
import kh.edu.istad.common.domain.valueobject.OrderId;
import kh.edu.istad.common.domain.valueobject.ProductId;
import kh.edu.istad.platform.order.client.adapter.CustomerServiceClientAdapter;
import kh.edu.istad.platform.order.client.config.ClientConfig;
import kh.edu.istad.platform.order.client.httpclient.CustomerHttpClient;
import kh.edu.istad.platform.order.domain.query.dto.InitialOrderResult;
import kh.edu.istad.platform.order.domain.query.dto.ProductResult;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import kh.edu.istad.platform.order.domain.port.output.client.ProductServiceClient;
import kh.edu.istad.platform.order.domain.port.output.message.OrderEventPublisher;
import kh.edu.istad.platform.order.domain.service.OrderDomainServiceImpl;
import kh.edu.istad.platform.order.domain.usecase.InitialOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.ValidateOrderPriceUseCase;
import kh.edu.istad.platform.order.persistence.adapter.OrderRepositoryAdapter;
import kh.edu.istad.platform.order.restapi.controller.OrderController;
import kh.edu.istad.platform.order.restapi.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.connection.R2dbcTransactionManager;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static io.r2dbc.spi.ConnectionFactoryOptions.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker = true)
class OrderPersistenceIntegrationTest {
    // The schema assigns tables to this role. Only the disposable container creates it.
    @Container
    static final PostgreSQLContainer database = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("orders_test").withUsername("iteuser").withPassword(UUID.randomUUID().toString());

    @EnableTransactionManagement
    static class Transactions { }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final ProductServiceClient products = mock(ProductServiceClient.class);
    private final OrderEventPublisher events = mock(OrderEventPublisher.class);
    private final CustomerHttpClient serviceClient = mock(CustomerHttpClient.class);
    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final UUID business = UUID.randomUUID();
    private final UUID product = UUID.randomUUID();
    private WebTestClient client;
    private OrderRepository orders;

    @BeforeAll
    static void schema() throws Exception {
        try (var connection = DriverManager.getConnection(database.getJdbcUrl(), database.getUsername(),
                database.getPassword()); var statement = connection.createStatement()) {
            for (String file : List.of("changelog-0001.sql", "changelog-0002.sql")) {
                var schema = new ClassPathResource("db/changelog/ddl/" + file);
                statement.execute(schema.getContentAsString(StandardCharsets.UTF_8));
            }
        }
    }

    @BeforeEach
    void setUp() {
        var factory = ConnectionFactories.get(ConnectionFactoryOptions.builder()
                .option(DRIVER, "postgresql").option(HOST, database.getHost())
                .option(PORT, database.getMappedPort(5432)).option(DATABASE, database.getDatabaseName())
                .option(USER, database.getUsername()).option(PASSWORD, database.getPassword()).build());
        context.register(OrderOwnershipTest.WebConfig.class, SecurityConfig.class, Transactions.class,
                GlobalExceptionHandler.class, OrderRepositoryAdapter.class);
        context.registerBean(R2dbcTransactionManager.class, () -> new R2dbcTransactionManager(factory));
        context.registerBean(R2dbcEntityTemplate.class, () -> new R2dbcEntityTemplate(factory));
        var alpha = UUID.randomUUID();
        var beta = UUID.randomUUID();
        context.registerBean(ReactiveJwtDecoder.class, () -> token -> Mono.just(Jwt.withTokenValue(token)
                .header("alg", "none").subject((token.equals("alpha") ? alpha : beta).toString())
                .claim("preferred_username", token)
                .claim("scope", token.equals("no-profile-scope") ? "orders.read" : "orders.read customer.read")
                .build()));

        var config = new ClientConfig();
        ReflectionTestUtils.setField(config, "customerServiceBaseUrl", "https://customer.invalid");
        var customerBuilder = config.customerIdentityBuilder().exchangeFunction(request -> {
            assertEquals("https://customer.invalid/api/customers/me", request.url().toString());
            var bearer = request.headers().getFirst(HttpHeaders.AUTHORIZATION);
            return switch (bearer) {
                case "Bearer alpha" -> profile(owner, "alpha");
                case "Bearer beta" -> profile(other, "beta");
                case "Bearer no-profile-scope" -> Mono.just(ClientResponse.create(HttpStatus.FORBIDDEN).build());
                default -> throw new AssertionError("Unexpected downstream identity");
            };
        });
        var customers = new CustomerServiceClientAdapter(serviceClient, customerBuilder);
        context.registerBean(OrderController.class, () -> {
            var repository = context.getBean(OrderRepository.class);
            return new OrderController(new InitialOrderUseCase(new OrderDomainServiceImpl(), repository, events,
                    new ValidateOrderPriceUseCase(products)), new QueryOrderUseCase(repository),
                    new QueryCustomerUseCase(customers));
        });
        context.refresh();
        orders = context.getBean(OrderRepository.class);
        client = WebTestClient.bindToApplicationContext(context).configureClient()
                .responseTimeout(Duration.ofSeconds(15)).build();
    }

    private Mono<ClientResponse> profile(UUID customerId, String username) {
        return Mono.just(ClientResponse.create(HttpStatus.OK).header(HttpHeaders.CONTENT_TYPE, "application/json")
                .body("""
                        {"customerId":"%s","username":"%s","status":"ACTIVE","segment":"SILVER"}
                        """.formatted(customerId, username)).build());
    }

    @AfterEach
    void close() {
        context.close();
        verifyNoInteractions(serviceClient);
    }

    @Test
    void persistedOrderIsVisibleOnlyToTheResolvedCustomer() {
        catalog();
        when(events.publishOrderCreated(any())).thenReturn(Mono.empty());
        var created = create(null, "10.00").expectStatus().isCreated()
                .expectBody(InitialOrderResult.class).returnResult().getResponseBody();
        assertNotNull(created);
        var id = created.orderId();
        var saved = orders.findById(new OrderId(id)).block(Duration.ofSeconds(5));
        assertNotNull(saved);
        assertEquals(owner, saved.getCustomerId().value());
        assertEquals(product, saved.getItems().getFirst().getProduct().getId().value());
        assertEquals(new BigDecimal("10.00"), saved.getPrice().amount());
        get(id, "alpha").expectStatus().isOk().expectBody().jsonPath("$.orderId").isEqualTo(id.toString());
        get(id, "beta").expectStatus().isNotFound();
        get(id, "no-profile-scope").expectStatus().isForbidden();
        verify(events).publishOrderCreated(any());
    }

    @Test
    void conflictingIdIsRejectedBeforePricingOrPersistence() {
        create(other, "10.00").expectStatus().isForbidden();
        verifyNoInteractions(products, events);
        assertNoOrdersForBusiness();
    }

    @Test
    void tamperedPriceIsRejectedBeforePersistence() {
        catalog();
        create(owner, "1.00").expectStatus().isBadRequest().expectBody()
                .jsonPath("$.detail").isEqualTo("Product price mismatch");
        verify(products).batchGetProducts(List.of(new ProductId(product)));
        verifyNoInteractions(events);
        assertNoOrdersForBusiness();
    }

    private void assertNoOrdersForBusiness() {
        var count = orders.findAll().filter(order -> business.equals(order.getBusinessId().value()))
                .count().block(Duration.ofSeconds(5));
        assertEquals(0L, count);
    }

    private void catalog() {
        var info = new ProductResult(new ProductId(product), new BusinessId(business), "test", "Sample", "",
                new Money(new BigDecimal("10.00")), "USD", 3, "ACTIVE");
        when(products.batchGetProducts(List.of(info.id()))).thenReturn(Mono.just(List.of(info)));
    }

    private WebTestClient.ResponseSpec create(UUID requestedOwner, String price) {
        return client.post().uri("/api/orders").headers(h -> h.setBearerAuth("alpha"))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"customerId":%s,"businessId":"%s","price":%s,
                         "deliveryAddress":{"street":"Test","postalCode":"00000","city":"Test"},
                         "items":[{"productId":"%s","quantity":1,"price":%s,"subTotal":%s}]}
                        """.formatted(requestedOwner == null ? "null" : '"' + requestedOwner.toString() + '"',
                                business, price, product, price, price))
                .exchange();
    }

    private WebTestClient.ResponseSpec get(UUID id, String token) {
        return client.get().uri("/api/orders/" + id).headers(h -> h.setBearerAuth(token)).exchange();
    }
}
