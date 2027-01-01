package kh.edu.istad.iam.infrastructure.config;

import java.util.List;
import kh.edu.istad.iam.application.result.AuthUserResult;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.FactorGrantedAuthority;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class IamAuthenticationConfigTest {
    @Test
    void socialLoginRetainsRoleAndTimestampWithoutAddingPermissions() {
        var user = mock(AuthUserResult.class);
        when(user.authorities()).thenReturn(List.of("ROLE_USER"));
        var mapped = IamAuthenticationConfig.authorities(user);
        assertEquals(2, mapped.size());
        assertEquals("ROLE_USER", mapped.getFirst().getAuthority());
        var factor = assertInstanceOf(FactorGrantedAuthority.class, mapped.getLast());
        assertEquals(FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY, factor.getAuthority());
        assertNotNull(factor.getIssuedAt());
    }
}
