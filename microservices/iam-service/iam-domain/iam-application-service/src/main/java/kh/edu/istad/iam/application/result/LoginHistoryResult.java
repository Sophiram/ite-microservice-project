package kh.edu.istad.iam.application.result;

import java.time.Instant;
import java.util.UUID;

public record LoginHistoryResult(
        Long id, UUID uuid, String username, String status, String ipAddress, String userAgent,
        String device, String location, String threatAssessment, boolean suspicious, Instant createdAt) { }
