package kh.edu.istad.iam.rest.controller;

import java.util.List;
import java.util.Optional;
import kh.edu.istad.iam.application.port.out.ClientMetadataRepository;
import kh.edu.istad.iam.application.result.ClientMetadataResult;
import kh.edu.istad.iam.application.usecase.QueryClientMetadataUseCase;
import kh.edu.istad.iam.rest.convert.IamJwtAuthenticationConverter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ClientsControllerTest {
    @Configuration
    @EnableMethodSecurity
    static class MethodSecurity { }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyAdminsCanReadMetadataAndMissingClientsReturn404() {
        var port = mock(ClientMetadataRepository.class);
        var client = new ClientMetadataResult("internal", "sample", "Sample", true,
                List.of("authorization_code", "custom"), List.of(), List.of(), List.of("read"), true, null);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(MethodSecurity.class);
            context.registerBean(ClientsController.class,
                    () -> new ClientsController(new QueryClientMetadataUseCase(port), null, null, null));
            context.refresh();
            var controller = context.getBean(ClientsController.class);
            authenticate("USER");
            assertThrows(AccessDeniedException.class, controller::listClients);
            assertThrows(AccessDeniedException.class, () -> controller.getClient("sample"));
            verifyNoInteractions(port);

            authenticate("ADMIN");
            when(port.findAllByIssuedAtDesc()).thenReturn(List.of(client));
            when(port.findByClientId("sample")).thenReturn(Optional.of(client));
            when(port.findById("internal")).thenReturn(Optional.of(client));
            var response = controller.listClients().getBody().getFirst();
            assertEquals(List.of("Authorization code", "custom"), response.grantTypes());
            assertEquals("Public", response.type());
            assertEquals("Recently", response.registered());
            assertNull(response.clientSecret());
            assertEquals(response, controller.getClient("sample").getBody());
            assertEquals(response, controller.getClient("internal").getBody());
            verify(port, never()).findByClientId("internal");
            var error = assertThrows(ResponseStatusException.class, () -> controller.getClient("missing"));
            assertEquals(404, error.getStatusCode().value());
        }
    }

    private void authenticate(String role) {
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none")
                .subject("test").claim("roles", List.of(role)).build();
        SecurityContextHolder.getContext().setAuthentication(new IamJwtAuthenticationConverter().convert(jwt));
    }
}
