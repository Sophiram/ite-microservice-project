package kh.edu.istad.platform.customer;

import com.mongodb.reactivestreams.client.MongoClient;
import com.mongodb.reactivestreams.client.MongoClients;
import kh.edu.istad.platform.customer.domain.service.CustomerDomainServiceImpl;
import kh.edu.istad.platform.customer.domain.usecase.InitiateCustomerUseCase;
import kh.edu.istad.platform.customer.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.customer.persistence.adapter.CustomerReactiveRepositoryAdapter;
import kh.edu.istad.platform.customer.persistence.document.CustomerDocument;
import kh.edu.istad.platform.customer.persistence.mapper.CustomerPersistenceMapperImpl;
import kh.edu.istad.platform.customer.persistence.repository.CustomerMongoRepository;
import kh.edu.istad.platform.customer.restapi.config.SecurityConfig;
import kh.edu.istad.platform.customer.restapi.controller.CustomerController;
import kh.edu.istad.platform.customer.restapi.exception.GlobalExceptionHandler;
import kh.edu.istad.platform.customer.restapi.mapper.CustomerWebMapperImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.repository.support.ReactiveMongoRepositoryFactory;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.config.EnableWebFlux;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker = true)
class CustomerProfileIntegrationTest {
    private static final String PASSWORD = UUID.randomUUID().toString();
    @Container
    static final GenericContainer<?> mongo = new GenericContainer<>("mongo:7.0")
            .withEnv("MONGO_INITDB_ROOT_USERNAME", "test")
            .withEnv("MONGO_INITDB_ROOT_PASSWORD", PASSWORD)
            .withExposedPorts(27017)
            // The image starts a temporary daemon for authentication setup before the real server.
            .waitingFor(Wait.forLogMessage(".*Waiting for connections.*", 2));

    @Configuration
    @EnableWebFlux
    static class WebConfig { }

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final ReactiveJwtDecoder decoder = mock(ReactiveJwtDecoder.class);
    private final UUID owner = UUID.randomUUID();
    private MongoClient connection;
    private CustomerMongoRepository documents;
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        connection = MongoClients.create("mongodb://test:" + PASSWORD + "@" + mongo.getHost() + ":"
                + mongo.getMappedPort(27017) + "/?authSource=admin&directConnection=true");
        var template = new ReactiveMongoTemplate(connection, "profiles_" + UUID.randomUUID());
        // Reproduce the manually provisioned index only in this test's temporary database.
        template.indexOps(CustomerDocument.class).createIndex(
                new Index().on("iamUserId", Sort.Direction.ASC).unique()).block(Duration.ofSeconds(30));
        documents = new ReactiveMongoRepositoryFactory(template).getRepository(CustomerMongoRepository.class);
        var repository = new CustomerReactiveRepositoryAdapter(documents, new CustomerPersistenceMapperImpl(), template);
        context.register(WebConfig.class, SecurityConfig.class, GlobalExceptionHandler.class);
        context.registerBean(ReactiveJwtDecoder.class, () -> decoder);
        context.registerBean(CustomerController.class, () -> new CustomerController(
                new InitiateCustomerUseCase(new CustomerDomainServiceImpl(), repository),
                new QueryCustomerUseCase(repository), null, null, null, null, null, new CustomerWebMapperImpl()));
        context.refresh();
        client = WebTestClient.bindToApplicationContext(context).configureClient()
                .responseTimeout(Duration.ofSeconds(15)).build();
    }

    @AfterEach
    void close() {
        context.close();
        if (connection != null) connection.close();
    }

    @Test
    void createsAndReadsOnlyTheProfileLinkedToTheVerifiedSubject() {
        identity(owner.toString(), "customer.read");
        create().expectStatus().isCreated().expectBody().jsonPath("$.username").isEqualTo("alpha");
        var saved = documents.findByIamUserId(owner.toString()).block(Duration.ofSeconds(5));
        assertNotNull(saved);
        me().expectStatus().isOk().expectBody()
                .jsonPath("$.customerId").isEqualTo(saved.getId())
                .jsonPath("$.status").isEqualTo("ACTIVE")
                .jsonPath("$.iamUserId").doesNotExist();

        identity(UUID.randomUUID().toString(), "customer.read");
        me().expectStatus().isNotFound();
    }

    @Test
    void duplicateOwnerCannotReplaceTheFirstMapping() {
        identity(owner.toString(), "customer.read");
        create().expectStatus().isCreated();
        var original = documents.findByIamUserId(owner.toString()).block(Duration.ofSeconds(5));
        assertNotNull(original);
        create().expectStatus().isEqualTo(409).expectBody()
                .jsonPath("$.detail").isEqualTo("A customer profile already exists for this account");
        assertEquals(1L, documents.count().block(Duration.ofSeconds(5)));
        me().expectStatus().isOk().expectBody().jsonPath("$.customerId").isEqualTo(original.getId());
    }

    @Test
    void rejectsAbsentAndMalformedIdentitiesAndNonMatchingScopes() {
        client.get().uri("/api/customers/me").exchange().expectStatus().isUnauthorized();
        client.post().uri("/api/customers").exchange().expectStatus().isUnauthorized();
        identity("invalid", "customer.read");
        me().expectStatus().isUnauthorized();
        create().expectStatus().isUnauthorized();
        for (String scope : new String[]{"customer:read", "customer:self", "openid profile"}) {
            identity(owner.toString(), scope);
            me().expectStatus().isForbidden();
            create().expectStatus().isForbidden();
        }
        assertEquals(0L, documents.count().block(Duration.ofSeconds(5)));
    }

    private void identity(String subject, String scope) {
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none").subject(subject)
                .claim("preferred_username", "alpha").claim("scope", scope).build();
        when(decoder.decode("synthetic")).thenReturn(Mono.just(jwt));
    }

    private WebTestClient.ResponseSpec create() {
        return client.post().uri("/api/customers").headers(h -> h.setBearerAuth("synthetic"))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"username":"alpha","familyName":"Example","givenName":"Test",
                         "email":"alpha@example.invalid","phoneNumber":"000"}
                        """).exchange();
    }

    private WebTestClient.ResponseSpec me() {
        return client.get().uri("/api/customers/me").headers(h -> h.setBearerAuth("synthetic")).exchange();
    }
}
