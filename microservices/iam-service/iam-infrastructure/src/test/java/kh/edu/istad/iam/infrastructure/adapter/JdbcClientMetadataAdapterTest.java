package kh.edu.istad.iam.infrastructure.adapter;

import java.time.Instant;
import java.util.List;
import kh.edu.istad.iam.application.result.ClientMetadataResult;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class JdbcClientMetadataAdapterTest {
    @Test
    void preservesDatabaseOrderAndSkipsUnreadableAndMissingRows() {
        var jdbc = mock(JdbcOperations.class);
        var clients = mock(RegisteredClientRepository.class);
        var adapter = new JdbcClientMetadataAdapter(jdbc, clients);
        when(jdbc.queryForList("SELECT id FROM oauth2_registered_client ORDER BY client_id_issued_at DESC",
                String.class)).thenReturn(List.of("new", "missing", "broken", "old"));
        when(clients.findById("new")).thenReturn(client("new"));
        when(clients.findById("broken")).thenThrow(new IllegalArgumentException());
        when(clients.findById("old")).thenReturn(client("old"));

        var results = adapter.findAllByIssuedAtDesc();
        assertEquals(List.of("new", "old"), results.stream().map(ClientMetadataResult::id).toList());
        assertEquals(new ClientMetadataResult("new", "new", "Sample", true,
                List.of("authorization_code"), List.of("https://example.invalid/callback"),
                List.of("https://example.invalid/logout"), List.of("read"), true, Instant.EPOCH), results.getFirst());
    }

    private RegisteredClient client(String id) {
        return RegisteredClient.withId(id).clientId(id).clientName("Sample").clientIdIssuedAt(Instant.EPOCH)
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://example.invalid/callback")
                .postLogoutRedirectUri("https://example.invalid/logout")
                .scope("read")
                .clientSettings(ClientSettings.builder().requireAuthorizationConsent(true).build())
                .build();
    }
}
