package kh.edu.istad.platform.order.restapi.store;

import kh.edu.istad.common.domain.valueobject.*;
import kh.edu.istad.iam.application.port.out.AssignmentRepository;
import kh.edu.istad.iam.application.port.out.UserRepository;
import kh.edu.istad.iam.application.usecase.user.LoadUserForAuthenticationUseCase;
import kh.edu.istad.iam.domain.entity.User;
import kh.edu.istad.platform.customer.domain.dto.CustomerResult;
import kh.edu.istad.platform.customer.domain.dto.InitiateCustomerCommand;
import kh.edu.istad.platform.customer.domain.entity.Customer;
import kh.edu.istad.platform.customer.domain.port.out.CustomerRepository;
import kh.edu.istad.platform.customer.domain.service.CustomerDomainServiceImpl;
import kh.edu.istad.platform.customer.domain.usecase.InitiateCustomerUseCase;
import kh.edu.istad.platform.customer.domain.usecase.QueryCustomerUseCase;
import kh.edu.istad.platform.order.domain.command.create.InitialOrderCommand;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.port.output.repository.OrderRepository;
import kh.edu.istad.platform.order.domain.port.output.client.ProductServiceClient;
import kh.edu.istad.platform.order.domain.port.output.message.OrderEventPublisher;
import kh.edu.istad.platform.order.domain.query.dto.ProductResult;
import kh.edu.istad.platform.order.domain.service.OrderDomainServiceImpl;
import kh.edu.istad.platform.order.domain.usecase.InitialOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.QueryOrderUseCase;
import kh.edu.istad.platform.order.domain.usecase.ValidateOrderPriceUseCase;
import kh.edu.istad.platform.product.domain.entity.Product;
import kh.edu.istad.platform.product.domain.port.out.ProductRepository;
import kh.edu.istad.platform.product.domain.service.QueryProductService;
import kh.edu.istad.platform.product.domain.valueobject.ProductStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

import static org.mockito.Mockito.*;

/** Single-process test doubles for outbound ports. No Spring Boot or discovery configuration is loaded. */
final class StoreFixture {
    record Login(String username, String passphrase) {}
    record Identity(UUID subject, String username) {}
    record Line(UUID productId, int quantity) {}
    record Cart(List<Line> items) {}
    record Receipt(UUID orderId, BigDecimal totalAmount, String currency, OrderStatus orderStatus,
                   List<InitialOrderCommand.OrderItemCommand> items, String lastPayment) {}

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final UserRepository users = mock(UserRepository.class);
    private final LoadUserForAuthenticationUseCase login = new LoadUserForAuthenticationUseCase(
            users, mock(AssignmentRepository.class), Clock.systemUTC());
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final QueryCustomerUseCase profiles = new QueryCustomerUseCase(customers);
    private final ProductRepository inventory = mock(ProductRepository.class);
    final QueryProductService catalog = new QueryProductService(inventory);
    private final UUID business = UUID.randomUUID();
    private final Map<UUID, Order> orders = new LinkedHashMap<>();
    private final Map<UUID, InitialOrderCommand> purchases = new HashMap<>();
    private final OrderRepository repository = mock(OrderRepository.class);
    private final QueryOrderUseCase query = new QueryOrderUseCase(repository);
    private final InitialOrderUseCase checkout;
    final StoreEvents events = new StoreEvents(orders);

    StoreFixture(String passphrase, String secondPassphrase) {
        Map<UUID, Customer> profilesBySubject = new HashMap<>();
        when(customers.save(any())).thenAnswer(call -> {
            Customer c = call.getArgument(0);
            if (profilesBySubject.putIfAbsent(c.getIamUserId(), c) != null) throw new IllegalStateException();
            return Mono.just(c);
        });
        when(customers.findByIamUserId(any())).thenAnswer(call ->
                Mono.justOrEmpty(profilesBySubject.get(call.getArgument(0))));
        seed(1L, "sora", passphrase);
        seed(2L, "dara", secondPassphrase);

        var products = List.of(
                product("wave", "Wave notebook", "Grid paper, lay-flat spine and a cobalt linen cover.", "8.50", 12),
                product("orb", "Orb lamp", "A warm reading light with a frosted globe and coral base.", "32.00", 4),
                product("loop", "Loop headphones", "Soft over-ear cushions with an adjustable band.", "48.00", 7),
                product("arc", "Arc mug", "Glazed stoneware with a generous sculpted handle.", "12.00", 8),
                product("field", "Field tote", "Heavy cotton canvas with two reinforced straps.", "16.50", 5),
                product("dot", "Dot speaker", "A compact desktop speaker with a woven grille.", "26.00", 0));
        when(inventory.findAll()).thenReturn(products);
        products.forEach(p -> when(inventory.findById(p.id().value())).thenReturn(Optional.of(p)));

        var client = mock(ProductServiceClient.class);
        when(client.batchGetProducts(anyList())).thenAnswer(call -> {
            List<ProductId> ids = call.getArgument(0);
            return Mono.just(ids.stream().map(id -> {
                var p = catalog.findById(id.value());
                return new ProductResult(id, new BusinessId(p.businessId()), p.sku(), p.name(), p.description(),
                        new Money(p.unitPrice()), p.currency(), p.availableQuantity(), p.status().name());
            }).toList());
        });
        when(repository.save(any())).thenAnswer(call -> {
            Order order = call.getArgument(0);
            orders.put(order.getId().value(), order);
            return Mono.just(order);
        });
        when(repository.findById(any())).thenAnswer(call ->
                Mono.justOrEmpty(orders.get(call.<OrderId>getArgument(0).value())));
        var publisher = mock(OrderEventPublisher.class);
        when(publisher.publishOrderCreated(any())).thenReturn(Mono.empty());
        checkout = new InitialOrderUseCase(new OrderDomainServiceImpl(), repository, publisher,
                new ValidateOrderPriceUseCase(client));
    }

    private Product product(String sku, String name, String description, String price, int stock) {
        return new Product(new ProductId(UUID.randomUUID()), new BusinessId(business), sku, name, description,
                new Money(new BigDecimal(price)), "USD", stock, ProductStatus.ACTIVE);
    }

    private void seed(long id, String name, String passphrase) {
        if (passphrase == null || passphrase.length() < 10) throw new IllegalStateException("Missing test passphrase");
        var user = User.register(name, name + "@example.invalid", encoder.encode(passphrase), null, Instant.now());
        user.setId(id);
        when(users.findByUsernameOrEmail(name)).thenReturn(Optional.of(user));
        new InitiateCustomerUseCase(new CustomerDomainServiceImpl(), customers)
                .execute(new InitiateCustomerCommand(name, "Test", name, user.getEmail(), null, user.getUuid())).block();
    }

    Identity authenticate(Login request) {
        if (request.username() == null || request.passphrase() == null ||
                users.findByUsernameOrEmail(request.username()).isEmpty()) throw new SecurityException();
        var user = login.execute(request.username());
        if (!encoder.matches(request.passphrase(), user.passwordHash())) throw new SecurityException();
        return new Identity(user.uuid(), user.username());
    }

    CustomerResult profile(UUID subject) {
        return profiles.findByIamUserId(subject).block();
    }

    Receipt place(UUID customer, Cart cart) {
        if (cart.items() == null || cart.items().isEmpty() || cart.items().size() > 6) throw new IllegalArgumentException();
        var seen = new HashSet<UUID>();
        var items = cart.items().stream().map(line -> {
            if (line == null || !seen.add(line.productId())) throw new IllegalArgumentException();
            kh.edu.istad.platform.product.domain.dto.ProductResult p = catalog.findAll().stream().filter(it -> it.id().equals(line.productId()))
                    .findFirst().orElseThrow(IllegalArgumentException::new);
            if (p.status() != ProductStatus.ACTIVE || line.quantity() < 1 || line.quantity() > p.availableQuantity())
                throw new IllegalArgumentException();
            return new InitialOrderCommand.OrderItemCommand(p.id(), line.quantity(), p.unitPrice(),
                    p.unitPrice().multiply(BigDecimal.valueOf(line.quantity())));
        }).toList();
        var total = items.stream().map(InitialOrderCommand.OrderItemCommand::subTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var command = new InitialOrderCommand(customer, business, total,
                new InitialOrderCommand.OrderAddressCommand("Studio 1", "12000", "Phnom Penh"), items);
        var result = checkout.executeForCustomer(command, customer).block();
        purchases.put(result.orderId(), command);
        return receipt(customer, result.orderId());
    }

    Receipt receipt(UUID customer, UUID orderId) {
        var summary = query.executeForCustomer(orderId, customer).blockOptional().orElseThrow();
        return new Receipt(orderId, summary.totalAmount(), summary.currency(), summary.orderStatus(),
                purchases.get(orderId).items(), events.lastStatus(orderId));
    }

    List<Receipt> history(UUID customer) {
        return orders.values().stream().filter(o -> o.getCustomerId().value().equals(customer))
                .map(o -> receipt(customer, o.getId().value())).toList().reversed();
    }
}
