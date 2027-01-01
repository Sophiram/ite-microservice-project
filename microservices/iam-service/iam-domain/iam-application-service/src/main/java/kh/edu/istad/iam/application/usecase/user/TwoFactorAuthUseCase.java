package kh.edu.istad.iam.application.usecase.user;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import kh.edu.istad.iam.application.command.RegisterUserCommand;
import kh.edu.istad.iam.application.port.out.EmailVerificationPort;
import kh.edu.istad.iam.application.port.out.PasswordHasher;
import kh.edu.istad.iam.application.port.out.UserRepository;

public final class TwoFactorAuthUseCase {
    private final UserRepository users;
    private final PasswordHasher passwords;
    private final EmailVerificationPort verification;
    private final RegisterUserUseCase register;
    private final Clock clock;
    private final Map<String, PendingRegistration> registrations = new ConcurrentHashMap<>();

    public TwoFactorAuthUseCase(UserRepository users, PasswordHasher passwords, EmailVerificationPort verification,
                                RegisterUserUseCase register, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.verification = verification;
        this.register = register;
        this.clock = clock;
    }

    private record PendingRegistration(RegisterUserCommand command, Instant expiresAt) { }

    public record ChallengeResult(String username, String email) { }

    public enum Failure {
        INVALID_CREDENTIALS, USER_NOT_FOUND, LOCKED, DISABLED, CANNOT_AUTHENTICATE,
        USERNAME_TAKEN, EMAIL_TAKEN, EXPIRED_REGISTRATION, INVALID_CODE, MISSING_EMAIL
    }

    public static final class Rejected extends RuntimeException {
        private final Failure failure;

        private Rejected(Failure failure) {
            super(failure.name());
            this.failure = failure;
        }

        public Failure failure() {
            return failure;
        }
    }

    public ChallengeResult beginLogin(String login, String password) {
        var user = users.findByUsernameOrEmail(login.trim())
                .orElseThrow(() -> new Rejected(Failure.INVALID_CREDENTIALS));
        if (user.getPasswordHash() == null || !passwords.matches(password, user.getPasswordHash())) {
            throw new Rejected(Failure.INVALID_CREDENTIALS);
        }
        if (!user.isAccountNonLocked()) throw new Rejected(Failure.LOCKED);
        if (!user.isEnabled() || user.isDeleted()) throw new Rejected(Failure.DISABLED);
        if (!user.canAuthenticate()) throw new Rejected(Failure.CANNOT_AUTHENTICATE);

        verification.sendVerificationEmail(user.getEmail(), user.getUsername());
        return new ChallengeResult(user.getUsername(), user.getEmail());
    }

    public String verifyLogin(String login, String code) {
        var user = users.findByUsernameOrEmail(login.trim())
                .orElseThrow(() -> new Rejected(Failure.USER_NOT_FOUND));
        verify(user.getEmail(), code);
        return user.getUsername();
    }

    public void beginRegistration(RegisterUserCommand command) {
        if (users.findByUsernameOrEmail(command.username()).isPresent()) throw new Rejected(Failure.USERNAME_TAKEN);
        if (users.findByEmail(command.email()).isPresent()) throw new Rejected(Failure.EMAIL_TAKEN);

        registrations.put(command.email(), new PendingRegistration(command, clock.instant().plusSeconds(900)));
        verification.sendVerificationEmail(command.email(), command.username());
    }

    public String verifyRegistration(String email, String code) {
        var pending = registrations.get(email);
        if (pending == null || clock.instant().isAfter(pending.expiresAt())) {
            throw new Rejected(Failure.EXPIRED_REGISTRATION);
        }
        verify(email, code);
        registrations.remove(email);
        try {
            return register.execute(pending.command()).username();
        } catch (Exception ex) {
            throw new RegistrationFailed(ex);
        }
    }

    public static final class RegistrationFailed extends RuntimeException {
        private RegistrationFailed(Exception cause) {
            super(cause.getMessage(), cause);
        }
    }

    public String resend(String address, String username) {
        String email = address == null ? "" : address.trim();
        if (email.isBlank() && username != null) {
            var user = users.findByUsernameOrEmail(username.trim());
            if (user.isPresent()) email = user.get().getEmail();
        }
        if (email.isBlank()) throw new Rejected(Failure.MISSING_EMAIL);
        verification.sendVerificationEmail(email, username);
        return email;
    }

    private void verify(String email, String code) {
        if (!verification.verifyCode(email, code)) throw new Rejected(Failure.INVALID_CODE);
    }
}
