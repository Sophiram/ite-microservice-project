package kh.edu.istad.platform.order.restapi.controller;

import kh.edu.istad.platform.order.domain.query.dto.OrderSummaryResult;
import kh.edu.istad.platform.order.domain.usecase.PayOrderUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

@RestController
@RequestMapping("/api/internal/orders")
public class InternalOrderController {

    private final PayOrderUseCase payOrderUseCase;
    private final String internalApiKey;

    public InternalOrderController(
            PayOrderUseCase payOrderUseCase,
            @Value("${payment.internal-api-key:${INTERNAL_API_KEY:}}") String internalApiKey
    ) {
        this.payOrderUseCase = payOrderUseCase;
        this.internalApiKey = internalApiKey != null ? internalApiKey : "";
    }

    @PostMapping("/{orderId}/pay")
    public Mono<ResponseEntity<OrderSummaryResult>> markOrderPaid(
            @PathVariable UUID orderId,
            @RequestHeader(value = "X-Internal-API-Key", required = false) String providedKey
    ) {
        if (internalApiKey.isBlank() || providedKey == null || !MessageDigest.isEqual(
                internalApiKey.getBytes(StandardCharsets.UTF_8),
                providedKey.getBytes(StandardCharsets.UTF_8))) {
            return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal API key"));
        }
        return payOrderUseCase.execute(orderId)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }
}
