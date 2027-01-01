package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.common.domain.valueobject.BusinessId;
import kh.edu.istad.common.domain.valueobject.Money;
import kh.edu.istad.common.domain.valueobject.ProductId;
import kh.edu.istad.platform.order.domain.command.create.InitialOrderCommand;
import kh.edu.istad.platform.order.domain.query.dto.ProductResult;
import kh.edu.istad.platform.order.domain.exception.OrderDomainException;
import kh.edu.istad.platform.order.domain.port.output.client.ProductServiceClient;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ValidateOrderPriceUseCaseTest {

    @Mock
    private ProductServiceClient productServiceClient;

    private ValidateOrderPriceUseCase useCase;

    private final UUID businessId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        useCase = new ValidateOrderPriceUseCase(
                productServiceClient
        );
    }

    private ProductResult product(String currency) {
        return new ProductResult(
                new ProductId(productId),
                new BusinessId(businessId),
                "P001",
                "Test Product",
                "Product Description",
                new Money(new BigDecimal("25.00")),
                currency,
                10,
                "ACTIVE"
        );
    }

    private InitialOrderCommand command(
            String price,
            String subtotal,
            String total
    ) {
        return new InitialOrderCommand(
                UUID.randomUUID(),
                businessId,
                new BigDecimal(total),
                new InitialOrderCommand.OrderAddressCommand(
                        "Street 1",
                        "12000",
                        "Phnom Penh"
                ),
                List.of(
                        new InitialOrderCommand.OrderItemCommand(
                                productId,
                                2,
                                new BigDecimal(price),
                                new BigDecimal(subtotal)
                        )
                )
        );
    }

    @Test
    void validOrderPrice() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of(product("USD"))));

        StepVerifier.create(
                useCase.execute(command("25.00", "50.00", "50.00"))
        ).verifyComplete();
    }

    @Test
    void invalidProductPrice() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of(product("USD"))));

        StepVerifier.create(
                        useCase.execute(command("1.00", "2.00", "2.00"))
                ).expectErrorMessage("Product price mismatch")
                .verify();
    }

    @Test
    void invalidSubtotal() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of(product("USD"))));

        StepVerifier.create(
                        useCase.execute(command("25.00", "40.00", "40.00"))
                ).expectErrorMessage("Product subtotal mismatch")
                .verify();
    }

    @Test
    void invalidOrderTotal() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of(product("USD"))));

        StepVerifier.create(
                        useCase.execute(command("25.00", "50.00", "60.00"))
                ).expectErrorMessage("Order total amount mismatch")
                .verify();
    }

    @Test
    void unsupportedCurrency() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of(product("KHR"))));

        StepVerifier.create(
                        useCase.execute(command("25.00", "50.00", "50.00"))
                ).expectErrorMessage("Unsupported product currency")
                .verify();
    }

    @Test
    void productNotFound() {

        when(productServiceClient.batchGetProducts(anyList()))
                .thenReturn(Mono.just(List.of()));

        StepVerifier.create(
                        useCase.execute(command("25.00", "50.00", "50.00"))
                ).expectError(OrderDomainException.class)
                .verify();
    }
}