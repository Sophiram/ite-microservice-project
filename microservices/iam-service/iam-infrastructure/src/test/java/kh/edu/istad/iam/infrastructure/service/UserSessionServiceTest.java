package kh.edu.istad.iam.infrastructure.service;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.junit.jupiter.api.Assertions.*;

class UserSessionServiceTest {
    private final UserSessionService sessions = new UserSessionService();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sessionsAndTerminationAreIsolatedByOwner() {
        assertThrows(AccessDeniedException.class, () -> sessions.findActiveSessions("127.0.0.1"));
        authenticate("alpha");
        sessions.findActiveSessions("127.0.0.1", null, "one");
        sessions.findActiveSessions("127.0.0.1", null, "two");

        authenticate("beta");
        assertEquals(1, sessions.findActiveSessions("127.0.0.1", null, "three").size());
        sessions.terminateSession("one");
        sessions.terminateAllOtherSessions("three");

        authenticate("alpha");
        var mine = sessions.findActiveSessions("127.0.0.1", null, "two");
        assertEquals(2, mine.size());
        assertTrue(mine.stream().anyMatch(session -> session.id().equals("one") && !session.current()));
        sessions.terminateAllOtherSessions("two");
        assertEquals(1, sessions.findActiveSessions("127.0.0.1", null, "two").size());
    }

    private void authenticate(String subject) {
        var jwt = Jwt.withTokenValue("synthetic").header("alg", "none")
                .subject(subject).claim("preferred_username", subject).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
