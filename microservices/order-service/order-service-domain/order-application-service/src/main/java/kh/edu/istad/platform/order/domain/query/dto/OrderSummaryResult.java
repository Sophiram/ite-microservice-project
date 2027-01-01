package kh.edu.istad.platform.order.domain.query.dto;

import kh.edu.istad.common.domain.valueobject.OrderStatus;
import kh.edu.istad.platform.order.domain.entity.Order;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderSummaryResult(
        UUID orderId,
        BigDecimal totalAmount,
        String currency,
        OrderStatus orderStatus
) {

    public static OrderSummaryResult from(Order order) {
        return new OrderSummaryResult(
                order.getId().value(),
                order.getPrice().amount(),
                order.getCurrency(),
                order.getOrderStatus()
        );
    }
}