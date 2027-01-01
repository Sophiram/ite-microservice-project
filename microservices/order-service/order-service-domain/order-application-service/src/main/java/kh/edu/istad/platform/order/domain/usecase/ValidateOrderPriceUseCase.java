package kh.edu.istad.platform.order.domain.usecase;

import kh.edu.istad.common.domain.valueobject.ProductId;
import kh.edu.istad.platform.order.domain.command.create.InitialOrderCommand;
import kh.edu.istad.platform.order.domain.query.dto.ProductResult;
import kh.edu.istad.platform.order.domain.exception.OrderDomainException;
import kh.edu.istad.platform.order.domain.exception.OrderPriceMismatchException;
import kh.edu.istad.platform.order.domain.port.output.client.ProductServiceClient;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ValidateOrderPriceUseCase {

    private final ProductServiceClient productServiceClient;

    public Mono<Void> execute(InitialOrderCommand command) {

        return Mono.defer(() -> {

            if (command == null ||
                    command.businessId() == null ||
                    command.items() == null ||
                    command.items().isEmpty()) {

                return Mono.error(
                        new OrderDomainException("Invalid order")
                );
            }

            for (var item : command.items()) {

                if (item == null ||
                        item.productId() == null ||
                        item.quantity() == null ||
                        item.quantity() <= 0) {

                    return Mono.error(
                            new OrderDomainException("Invalid order item")
                    );
                }
            }

            List<ProductId> productIds = command.items()
                    .stream()
                    .map(item -> new ProductId(item.productId()))
                    .distinct()
                    .toList();

            return productServiceClient.batchGetProducts(productIds)

                    .switchIfEmpty(Mono.error(
                            new OrderDomainException("Products not found")
                    ))

                    .flatMap(products -> {

                        BigDecimal totalAmount = BigDecimal.ZERO;

                        for (var item : command.items()) {

                            ProductResult product = products.stream()
                                    .filter(p -> p.id() != null
                                            && item.productId().equals(p.id().value()))
                                    .findFirst()
                                    .orElseThrow(() ->
                                            new OrderDomainException("Product not found")
                                    );

                            if (product.businessId() == null ||
                                    !command.businessId().equals(
                                            product.businessId().value()
                                    )) {

                                throw new OrderDomainException(
                                        "Product does not belong to business"
                                );
                            }

                            if (!"USD".equals(product.currency())) {
                                throw new OrderDomainException(
                                        "Unsupported product currency"
                                );
                            }

                            if (product.unitPrice() == null ||
                                    product.unitPrice().amount() == null) {
                                throw new OrderDomainException(
                                        "Invalid product price"
                                );
                            }

                            BigDecimal unitPrice =
                                    product.unitPrice().amount();

                            if (unitPrice.signum() <= 0 ||
                                    unitPrice.stripTrailingZeros().scale() > 2) {
                                throw new OrderDomainException(
                                        "Invalid product price"
                                );
                            }

                            BigDecimal subTotal = unitPrice.multiply(
                                    BigDecimal.valueOf(item.quantity())
                            );

                            if (item.price() == null ||
                                    item.price().compareTo(unitPrice) != 0) {

                                throw new OrderPriceMismatchException(
                                        "Product price mismatch"
                                );
                            }

                            if (item.subTotal() == null ||
                                    item.subTotal().compareTo(subTotal) != 0) {

                                throw new OrderPriceMismatchException(
                                        "Product subtotal mismatch"
                                );
                            }

                            totalAmount = totalAmount.add(subTotal);
                        }

                        if (command.price() == null ||
                                command.price().compareTo(totalAmount) != 0) {

                            throw new OrderPriceMismatchException(
                                    "Order total amount mismatch"
                            );
                        }

                        return Mono.empty();
                    });
        });
    }
}
