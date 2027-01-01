package kh.edu.istad.iam.application.result;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResult(
        Long id, UUID uuid, String action, String actor, String target, String details, String clientIp, Instant createdAt) { }
