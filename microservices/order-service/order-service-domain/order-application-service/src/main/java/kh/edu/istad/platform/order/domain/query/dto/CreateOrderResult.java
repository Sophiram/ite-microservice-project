package kh.edu.istad.platform.order.domain.query.dto;

import kh.edu.istad.common.domain.valueobject.OrderStatus;

import java.util.UUID;

public record CreateOrderResult(
        UUID id,
        UUID customerId,
        UUID businessId,
        UUID trackingId,
        OrderStatus orderStatus,
        String message
) {
}
