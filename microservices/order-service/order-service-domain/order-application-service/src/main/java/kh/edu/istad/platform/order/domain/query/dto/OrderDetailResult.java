package kh.edu.istad.platform.order.domain.query.dto;

import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.command.create.InitialOrderCommand.OrderAddressCommand;
import kh.edu.istad.platform.order.domain.entity.Order;
import kh.edu.istad.platform.order.domain.entity.OrderItem;
import kh.edu.istad.platform.order.domain.valueobject.StreetAddress;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrderDetailResult(
        UUID orderId,
        UUID trackingId,
        UUID customerId,
        UUID businessId,
        BigDecimal totalAmount,
        String currency,
        OrderStatus orderStatus,
        OrderAddressCommand deliveryAddress,
        List<OrderItemDetail> items
) {
    public record OrderItemDetail(
            UUID productId,
            Integer quantity,
            BigDecimal price,
            BigDecimal subTotal
    ) {
        public static OrderItemDetail from(OrderItem item) {
            return new OrderItemDetail(
                    item.getProduct() != null && item.getProduct().getId() != null
                            ? item.getProduct().getId().value() : null,
                    item.getQuantity(),
                    item.getPrice() != null ? item.getPrice().amount() : BigDecimal.ZERO,
                    item.getSubTotal() != null ? item.getSubTotal().amount() : BigDecimal.ZERO
            );
        }
    }

    public static OrderDetailResult from(Order order) {
        StreetAddress addr = order.getDeliveryAddress();
        OrderAddressCommand addressDto = addr != null
                ? new OrderAddressCommand(addr.street(), addr.postalCode(), addr.city())
                : null;
        List<OrderItemDetail> itemDtos = order.getItems() != null
                ? order.getItems().stream().map(OrderItemDetail::from).toList()
                : List.of();
        return new OrderDetailResult(
                order.getId() != null ? order.getId().value() : null,
                order.getTrackingId() != null ? order.getTrackingId().value() : null,
                order.getCustomerId() != null ? order.getCustomerId().value() : null,
                order.getBusinessId() != null ? order.getBusinessId().value() : null,
                order.getPrice() != null ? order.getPrice().amount() : BigDecimal.ZERO,
                order.getCurrency(),
                order.getOrderStatus(),
                addressDto,
                itemDtos
        );
    }
}
