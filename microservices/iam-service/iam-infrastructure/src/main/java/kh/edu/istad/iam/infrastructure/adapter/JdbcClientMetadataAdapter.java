package kh.edu.istad.iam.infrastructure.adapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import kh.edu.istad.iam.application.port.out.ClientMetadataRepository;
import kh.edu.istad.iam.application.result.ClientMetadataResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class JdbcClientMetadataAdapter implements ClientMetadataRepository {
    private final JdbcOperations jdbc;
    private final RegisteredClientRepository clients;

    @Override
    public List<ClientMetadataResult> findAllByIssuedAtDesc() {
        List<String> ids = jdbc.queryForList(
                "SELECT id FROM oauth2_registered_client ORDER BY client_id_issued_at DESC", String.class);
        List<ClientMetadataResult> results = new ArrayList<>();
        for (String id : ids) {
            try {
                findById(id).ifPresent(results::add);
            } catch (Exception ex) {
                log.warn("Skipping unreadable registered client ({})", ex.getClass().getSimpleName());
            }
        }
        return results;
    }

    @Override
    public Optional<ClientMetadataResult> findById(String id) {
        return Optional.ofNullable(clients.findById(id)).map(this::metadata);
    }

    @Override
    public Optional<ClientMetadataResult> findByClientId(String clientId) {
        return Optional.ofNullable(clients.findByClientId(clientId)).map(this::metadata);
    }

    private ClientMetadataResult metadata(RegisteredClient client) {
        return new ClientMetadataResult(client.getId(), client.getClientId(), client.getClientName(),
                client.getClientAuthenticationMethods().contains(ClientAuthenticationMethod.NONE),
                client.getAuthorizationGrantTypes().stream().map(AuthorizationGrantType::getValue).toList(),
                List.copyOf(client.getRedirectUris()), List.copyOf(client.getPostLogoutRedirectUris()),
                List.copyOf(client.getScopes()), client.getClientSettings().isRequireAuthorizationConsent(),
                client.getClientIdIssuedAt());
    }
}
