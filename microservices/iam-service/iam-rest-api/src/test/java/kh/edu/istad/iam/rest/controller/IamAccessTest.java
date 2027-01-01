package kh.edu.istad.iam.rest.controller;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import kh.edu.istad.iam.application.port.out.LoginHistoryRepository;
import kh.edu.istad.iam.application.port.out.StoredSessionRepository;
import kh.edu.istad.iam.application.usecase.AuditLogUseCase;
import kh.edu.istad.iam.application.usecase.LoginHistoryUseCase;
import kh.edu.istad.iam.application.usecase.SystemConfigUseCase;
import kh.edu.istad.iam.application.usecase.user.DeleteUserUseCase;
import kh.edu.istad.iam.application.usecase.user.StoredSessionUseCase;
import kh.edu.istad.iam.rest.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(IamAccessTest.Config.class)
class IamAccessTest {
    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, UserSessionController.class, StoredSessionUseCase.class,
            LoginHistoryController.class, AuditLogController.class, SystemConfigController.class})
    static class Config {
        @Bean
        LoginHistoryUseCase history(LoginHistoryRepository repository) {
            return new LoginHistoryUseCase(repository, Clock.systemUTC());
        }

        @Bean
        UsersController users(DeleteUserUseCase deleteUser) {
            return new UsersController(null, null, null, null, null, null, null, null, null, null,
                    null, deleteUser, null, null, null, null, null, null, null);
        }
    }

    @MockitoBean JwtDecoder decoder;
    @MockitoBean StoredSessionRepository sessions;
    @MockitoBean LoginHistoryRepository history;
    @MockitoBean DeleteUserUseCase deleteUser;
    @MockitoBean AuditLogUseCase audit;
    @MockitoBean SystemConfigUseCase config;
    private MockMvc mvc;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(decoder.decode("ordinary")).thenReturn(token("USER"));
        when(decoder.decode("administrator")).thenReturn(token("ADMIN"));
    }

    private Jwt token(String role) {
        return Jwt.withTokenValue("synthetic").header("alg", "none").subject(UUID.randomUUID().toString())
                .claim("preferred_username", "alpha").claim("roles", List.of(role)).build();
    }

    @Test
    void emptyPersonalQueriesNeverReadGlobalRows() throws Exception {
        for (String path : List.of("/api/me/user-sessions", "/api/me/login-history")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer ordinary"))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
        }
        verify(sessions).findByUsername("alpha");
        verify(history).findByUsername("alpha");
        verifyNoMoreInteractions(sessions, history);
    }

    @Test
    void ownerPredicateAppliesToDeletionAndDoesNotLeakExistence() throws Exception {
        when(sessions.deleteByIdAndUsername("mine", "alpha")).thenReturn(true);
        mvc.perform(delete("/api/me/user-sessions/foreign").header("Authorization", "Bearer ordinary"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/me/user-sessions/mine").header("Authorization", "Bearer ordinary"))
                .andExpect(status().isOk());
        verify(sessions).deleteByIdAndUsername("foreign", "alpha");
        verify(sessions, never()).deleteById(anyString());
    }

    @Test
    void authenticatedUsersDoNotInheritAdminAccess() throws Exception {
        for (String path : List.of("/api/admin/sessions", "/api/admin/login-history",
                "/api/system/config", "/api/audit-logs")) {
            mvc.perform(get(path).header("Authorization", "Bearer ordinary")).andExpect(status().isForbidden());
        }
        var id = UUID.randomUUID();
        mvc.perform(delete("/api/users/{uuid}", id).header("Authorization", "Bearer ordinary"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/sessions/foreign").header("Authorization", "Bearer ordinary"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(sessions, history, deleteUser, audit, config);
        mvc.perform(delete("/api/users/{uuid}", id).header("Authorization", "Bearer administrator"))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/sessions/foreign").header("Authorization", "Bearer administrator"))
                .andExpect(status().isOk());
        verify(deleteUser).execute(id);
        verify(sessions).deleteById("foreign");
    }
}
