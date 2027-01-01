package kh.edu.istad.iam.application.result;

import java.time.Instant;

public record AccountDeactivationResult(String status, String username, Instant requestedAt) { }
