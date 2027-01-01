package kh.edu.istad.iam.application.result;

import java.time.Instant;
import java.util.List;

public record ClientMetadataResult(
        String id, String clientId, String name, boolean publicClient,
        List<String> grantTypes, List<String> redirectUris, List<String> signoutUris,
        List<String> scopes, boolean consent, Instant issuedAt) { }
