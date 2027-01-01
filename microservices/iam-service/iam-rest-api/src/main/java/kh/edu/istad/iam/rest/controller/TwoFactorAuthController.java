package kh.edu.istad.iam.rest.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.util.Map;
import kh.edu.istad.iam.application.command.RegisterUserCommand;
import kh.edu.istad.iam.application.usecase.user.LoadUserForAuthenticationUseCase;
import kh.edu.istad.iam.application.usecase.user.TwoFactorAuthUseCase;
import kh.edu.istad.iam.domain.entity.Profile;
import kh.edu.istad.iam.rest.security.TwoFactorSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/2fa")
@RequiredArgsConstructor
public class TwoFactorAuthController {

    private final TwoFactorAuthUseCase twoFactor;
    private final LoadUserForAuthenticationUseCase loadUserUseCase;
    private final TwoFactorSession session;
    private final RequestCache requestCache;

    public record LoginStep1Request(@NotBlank String username, @NotBlank String password) {}
    public record LoginStep2Request(@NotBlank String username, @NotBlank String code) {}

    public record RegisterStep1Request(
            String givenName,
            String familyName,
            @NotBlank String username,
            @NotBlank String email,
            @NotBlank String password,
            String confirmPassword,
            String locale
    ) {}

    public record RegisterStep2Request(@NotBlank String email, @NotBlank String code) {}
    public record ResendCodeRequest(String email, String username) {}

    @PostMapping("/login-step1")
    public ResponseEntity<?> loginStep1(@RequestBody LoginStep1Request req) {
        var challenge = twoFactor.beginLogin(req.username(), req.password());
        return challengeResponse("username", challenge.username(), challenge.email());
    }

    @PostMapping("/verify-login")
    public ResponseEntity<?> verifyLogin(@RequestBody LoginStep2Request req,
                                         HttpServletRequest request, HttpServletResponse response) {
        return signIn(twoFactor.verifyLogin(req.username(), req.code()), request, response);
    }

    @PostMapping("/register-step1")
    public ResponseEntity<?> registerStep1(@RequestBody RegisterStep1Request req) {
        if (req.password() == null || req.password().length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("error", "Password must be at least 8 characters long."));
        }
        if (req.confirmPassword() != null && !req.password().equals(req.confirmPassword())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Passwords do not match."));
        }

        String username = req.username().trim();
        String email = req.email().trim().toLowerCase();

        RegisterUserCommand command = new RegisterUserCommand(
                username,
                email,
                req.password(),
                Profile.of(
                        req.givenName() != null ? req.givenName().trim() : "Sophiram",
                        req.familyName() != null ? req.familyName().trim() : "Sorn",
                        req.locale() != null ? req.locale() : "km"
                )
        );

        twoFactor.beginRegistration(command);
        return challengeResponse("email", email, email);
    }

    @PostMapping("/verify-register")
    public ResponseEntity<?> verifyRegister(@RequestBody RegisterStep2Request req,
                                            HttpServletRequest request, HttpServletResponse response) {
        String email = req.email().trim().toLowerCase();
        String username = twoFactor.verifyRegistration(email, req.code());
        try {
            return signIn(username, request, response);
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/resend")
    public ResponseEntity<?> resendCode(@RequestBody ResendCodeRequest req) {
        String email = twoFactor.resend(req.email(), req.username());
        return ResponseEntity.ok(Map.of("success", true, "message", "Verification code resent to " + maskEmail(email)));
    }

    private ResponseEntity<?> signIn(String username, HttpServletRequest request, HttpServletResponse response) {
        String redirectUrl = redirectAfterLogin(request, response);
        session.establish(username, loadUserUseCase.execute(username), request, response);
        return ResponseEntity.ok(Map.of("success", true, "username", username, "redirectUrl", redirectUrl));
    }

    private String redirectAfterLogin(HttpServletRequest request, HttpServletResponse response) {
        SavedRequest savedRequest = requestCache.getRequest(request, response);
        if (savedRequest == null) return "/";

        requestCache.removeRequest(request, response);
        URI redirect = URI.create(savedRequest.getRedirectUrl());
        String path = redirect.getRawPath();
        if (path == null || !path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalStateException("Saved login request has an invalid redirect path");
        }
        return path + (redirect.getRawQuery() == null ? "" : "?" + redirect.getRawQuery());
    }

    private ResponseEntity<?> challengeResponse(String key, String value, String email) {
        String masked = maskEmail(email);
        return ResponseEntity.ok(Map.of("step", "2fa_required", key, value, "emailMasked", masked,
                "message", "2-Step verification code sent to " + masked));
    }

    @ExceptionHandler(TwoFactorAuthUseCase.RegistrationFailed.class)
    ResponseEntity<?> registrationFailed(TwoFactorAuthUseCase.RegistrationFailed ex) {
        return error(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(TwoFactorAuthUseCase.Rejected.class)
    ResponseEntity<?> rejected(TwoFactorAuthUseCase.Rejected ex) {
        return switch (ex.failure()) {
            case INVALID_CREDENTIALS -> error(HttpStatus.UNAUTHORIZED, "Invalid username or password");
            case USER_NOT_FOUND -> error(HttpStatus.UNAUTHORIZED, "User not found");
            case LOCKED -> suspended("account_locked", "Account has been locked. Please contact your system administrator.");
            case DISABLED -> suspended("account_disabled", "Account has been deactivated by an administrator.");
            case CANNOT_AUTHENTICATE -> suspended("account_disabled", "Account is disabled or locked.");
            case USERNAME_TAKEN -> error(HttpStatus.BAD_REQUEST, "Username already exists.");
            case EMAIL_TAKEN -> error(HttpStatus.BAD_REQUEST, "Email already exists.");
            case EXPIRED_REGISTRATION -> error(HttpStatus.BAD_REQUEST, "Registration session expired. Please sign up again.");
            case INVALID_CODE -> error(HttpStatus.BAD_REQUEST, "Invalid or expired verification code. Please try again.");
            case MISSING_EMAIL -> error(HttpStatus.BAD_REQUEST, "Recipient email not found.");
        };
    }

    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

    private ResponseEntity<?> suspended(String reason, String message) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", message, "reason", reason, "status", "suspended"));
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) return email;
        int atIndex = email.indexOf('@');
        String name = email.substring(0, atIndex);
        String domain = email.substring(atIndex);
        if (name.length() <= 2) {
            return name.charAt(0) + "***" + domain;
        }
        return name.charAt(0) + "***" + name.charAt(name.length() - 1) + domain;
    }
}
