package kh.edu.istad.iam.application.result;

import java.time.Instant;

public record StoredSessionResult(
        String id, String username, String device, String browser, String ipAddress,
        String location, Boolean current, String lastActive, Instant createdAt) { }
