package kh.edu.istad.iam.application.port.out;

import java.util.List;
import java.util.Optional;
import kh.edu.istad.iam.application.result.ClientMetadataResult;

public interface ClientMetadataRepository {
    List<ClientMetadataResult> findAllByIssuedAtDesc();
    Optional<ClientMetadataResult> findById(String id);
    Optional<ClientMetadataResult> findByClientId(String clientId);
}
