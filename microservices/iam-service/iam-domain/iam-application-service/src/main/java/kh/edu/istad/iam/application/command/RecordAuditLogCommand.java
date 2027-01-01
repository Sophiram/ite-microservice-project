package kh.edu.istad.iam.application.command;

public record RecordAuditLogCommand(
        String action, String actor, String target, String details, String clientIp) { }
