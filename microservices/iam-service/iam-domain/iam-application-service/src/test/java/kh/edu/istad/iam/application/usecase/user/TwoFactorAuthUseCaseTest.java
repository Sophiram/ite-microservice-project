package kh.edu.istad.iam.application.usecase.user;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import kh.edu.istad.iam.application.command.RegisterUserCommand;
import kh.edu.istad.iam.application.port.out.EmailVerificationPort;
import kh.edu.istad.iam.application.port.out.PasswordHasher;
import kh.edu.istad.iam.application.port.out.UserRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TwoFactorAuthUseCaseTest {
    private final Clock clock = mock(Clock.class);
    private final UserRepository users = mock(UserRepository.class);
    private final EmailVerificationPort verification = mock(EmailVerificationPort.class);
    private final RegisterUserUseCase register = mock(RegisterUserUseCase.class);
    private final TwoFactorAuthUseCase flow = new TwoFactorAuthUseCase(
            users, mock(PasswordHasher.class), verification, register, clock);

    @Test
    void invalidCredentialsDoNotDispatchEmail() {
        var failure = assertThrows(TwoFactorAuthUseCase.Rejected.class, () -> flow.beginLogin("unknown", ""));
        assertEquals(TwoFactorAuthUseCase.Failure.INVALID_CREDENTIALS, failure.failure());
        verifyNoInteractions(verification);
    }

    @Test
    void invalidAndExpiredChallengesDoNotRegister() {
        String email = "sample@example.invalid";
        when(clock.instant()).thenReturn(Instant.EPOCH, Instant.EPOCH, Instant.EPOCH.plusSeconds(901));
        flow.beginRegistration(new RegisterUserCommand("sample", email, UUID.randomUUID().toString(), null));
        verify(verification).sendVerificationEmail(email, "sample");
        assertEquals(TwoFactorAuthUseCase.Failure.INVALID_CODE, assertThrows(TwoFactorAuthUseCase.Rejected.class,
                () -> flow.verifyRegistration(email, "invalid")).failure());
        assertEquals(TwoFactorAuthUseCase.Failure.EXPIRED_REGISTRATION, assertThrows(TwoFactorAuthUseCase.Rejected.class,
                () -> flow.verifyRegistration(email, "expired")).failure());
        verifyNoInteractions(register);
    }

    @Test
    void principalUuidTakesPrecedenceOverOtherAttributes() {
        var id = UUID.randomUUID();
        var lookup = new GetUserUseCase(users, null, clock);
        assertEquals(id, lookup.resolveUuid(id.toString(), "sample", null, "fallback").orElseThrow());
        verifyNoInteractions(users);
    }
}
