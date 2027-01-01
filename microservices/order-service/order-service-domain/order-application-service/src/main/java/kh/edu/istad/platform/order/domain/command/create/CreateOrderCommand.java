package kh.edu.istad.platform.order.domain.command.create;

import kh.edu.istad.platform.order.domain.entity.OrderItem;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CreateOrderCommand(
        UUID customerId,
        UUID businessId,
        BigDecimal price,
        List<CommandOrderItem> items,
        CommandOrderAddress address
) {
}
