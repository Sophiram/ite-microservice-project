package kh.edu.istad.iam.rest.controller;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import kh.edu.istad.iam.application.port.out.EmailVerificationPort;
import kh.edu.istad.iam.application.port.out.PasswordHasher;
import kh.edu.istad.iam.application.port.out.UserRepository;
import kh.edu.istad.iam.application.result.AuthUserResult;
import kh.edu.istad.iam.application.usecase.user.LoadUserForAuthenticationUseCase;
import kh.edu.istad.iam.application.usecase.user.RegisterUserUseCase;
import kh.edu.istad.iam.application.usecase.user.TwoFactorAuthUseCase;
import kh.edu.istad.iam.domain.entity.User;
import kh.edu.istad.iam.rest.security.TwoFactorSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TwoFactorAuthControllerTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyVerifiedCodeCreatesSessionWithLoadedAuthorities() throws Exception {
        var users = mock(UserRepository.class);
        var email = mock(EmailVerificationPort.class);
        var loader = mock(LoadUserForAuthenticationUseCase.class);
        var requestCache = mock(RequestCache.class);
        var flow = new TwoFactorAuthUseCase(users, mock(PasswordHasher.class), email,
                mock(RegisterUserUseCase.class), Clock.systemUTC());
        var mvc = MockMvcBuilders.standaloneSetup(new TwoFactorAuthController(
                        flow, loader, new TwoFactorSession(), requestCache))
                .build();
        var user = mock(User.class);
        when(user.getUsername()).thenReturn("sample");
        when(user.getEmail()).thenReturn("sample@example.invalid");
        when(users.findByUsernameOrEmail("sample")).thenReturn(Optional.of(user));
        when(email.verifyCode("sample@example.invalid", "synthetic")).thenReturn(false, true);
        var request = post("/api/auth/2fa/verify-login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"sample","code":"synthetic"}
                        """);
        var rejected = mvc.perform(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid or expired verification code. Please try again."))
                .andReturn();
        assertNull(rejected.getRequest().getSession(false));
        verifyNoInteractions(loader);

        var principal = mock(AuthUserResult.class);
        when(principal.authorities()).thenReturn(List.of("ROLE_USER"));
        when(loader.execute("sample")).thenReturn(principal);
        var savedRequest = mock(SavedRequest.class);
        when(savedRequest.getRedirectUrl()).thenReturn(
                "http://localhost:9000/oauth2/authorize?client_id=ecommerce-storefront&state=oauth-state");
        when(requestCache.getRequest(any(), any())).thenReturn(savedRequest);
        var accepted = mvc.perform(request).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("sample"))
                .andExpect(jsonPath("$.redirectUrl")
                        .value("/oauth2/authorize?client_id=ecommerce-storefront&state=oauth-state"))
                .andReturn();
        verify(requestCache).removeRequest(any(), any());
        var session = accepted.getRequest().getSession(false);
        assertNotNull(session);
        var context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals("sample", context.getAuthentication().getName());
        var details = (org.springframework.security.core.userdetails.UserDetails) context.getAuthentication().getPrincipal();
        assertEquals("sample", details.getUsername());
        assertNull(details.getPassword());
        assertNull(context.getAuthentication().getCredentials());
        assertEquals(List.of("ROLE_USER"), details.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).toList());
        var factor = context.getAuthentication().getAuthorities().stream()
                .filter(FactorGrantedAuthority.class::isInstance)
                .map(FactorGrantedAuthority.class::cast).findFirst().orElseThrow();
        assertNotNull(factor.getIssuedAt());
        assertEquals(List.of("ROLE_USER", FactorGrantedAuthority.OTT_AUTHORITY), context.getAuthentication().getAuthorities().stream()
                .map(authority -> authority.getAuthority()).toList());
    }
}
