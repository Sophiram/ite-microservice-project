package kh.edu.istad.iam.rest.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import kh.edu.istad.iam.application.result.AuthUserResult;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

@Component
public class TwoFactorSession {
    private final SecurityContextRepository repository = new HttpSessionSecurityContextRepository();

    public void establish(String username, AuthUserResult user, HttpServletRequest request, HttpServletResponse response) {
        var authorities = user.authorities().stream().map(SimpleGrantedAuthority::new).toList();
        // Use the same principal type as form login. IamTokenConfig resolves its
        // username to the stable IAM UUID when issuing access and ID tokens.
        var principal = new User(username, "", user.enabled(), user.accountNonExpired(),
                user.credentialsNonExpired(), user.accountNonLocked(), authorities);
        principal.eraseCredentials();
        if (request.getSession(false) != null) request.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        // Spring Security derives OIDC auth_time from the verified factor, not a role.
        var verified = new ArrayList<GrantedAuthority>(authorities);
        verified.add(FactorGrantedAuthority.fromAuthority(FactorGrantedAuthority.OTT_AUTHORITY));
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, verified));
        SecurityContextHolder.setContext(context);
        repository.saveContext(context, request, response);
    }
}
