package kh.edu.istad.iam.application.usecase;

import java.util.List;
import java.util.Optional;
import kh.edu.istad.iam.application.port.out.ClientMetadataRepository;
import kh.edu.istad.iam.application.result.ClientMetadataResult;

public final class QueryClientMetadataUseCase {
    private final ClientMetadataRepository clients;

    public QueryClientMetadataUseCase(ClientMetadataRepository clients) {
        this.clients = clients;
    }

    public List<ClientMetadataResult> list() {
        return clients.findAllByIssuedAtDesc();
    }

    public Optional<ClientMetadataResult> find(String id) {
        return clients.findById(id).or(() -> clients.findByClientId(id));
    }
}
