package kh.edu.istad.iam.rest.controller;

import java.util.List;
import kh.edu.istad.iam.application.result.ConnectedApplicationResult;
import kh.edu.istad.iam.application.usecase.ListConnectedApplicationsUseCase;
import kh.edu.istad.iam.application.usecase.RevokeConnectedApplicationUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/connected-apps")
@RequiredArgsConstructor
public class ConnectedApplicationsController {

    private final ListConnectedApplicationsUseCase listConnectedApplicationsUseCase;
    private final RevokeConnectedApplicationUseCase revokeConnectedApplicationUseCase;

    @GetMapping
    public List<ConnectedApplicationResult> listConnectedApps() {
        return listConnectedApplicationsUseCase.execute();
    }

    @DeleteMapping("/{clientId}")
    public ResponseEntity<Void> revokeConnectedApp(@PathVariable String clientId) {
        return revokeConnectedApplicationUseCase.execute(clientId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}
