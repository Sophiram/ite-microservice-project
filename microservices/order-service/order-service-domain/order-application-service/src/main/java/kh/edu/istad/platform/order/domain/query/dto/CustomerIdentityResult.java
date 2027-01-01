package kh.edu.istad.platform.order.domain.query.dto;

import java.util.UUID;

public record CustomerIdentityResult(
        UUID customerId,
        String username,
        String status
) {
}