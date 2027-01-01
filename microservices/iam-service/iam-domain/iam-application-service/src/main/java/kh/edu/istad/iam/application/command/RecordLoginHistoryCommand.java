package kh.edu.istad.iam.application.command;

public record RecordLoginHistoryCommand(
        String username, String status, String ipAddress, String userAgent,
        String device, String location, String threatAssessment, boolean suspicious) { }
