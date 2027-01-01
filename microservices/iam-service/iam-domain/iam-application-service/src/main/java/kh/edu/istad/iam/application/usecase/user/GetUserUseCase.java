package kh.edu.istad.iam.application.usecase.user;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import kh.edu.istad.iam.application.port.out.AssignmentRepository;
import kh.edu.istad.iam.application.port.out.UserRepository;
import kh.edu.istad.iam.application.result.UserResult;
import kh.edu.istad.iam.application.usecase.UseCaseSupport;
import kh.edu.istad.iam.domain.entity.User;

import static kh.edu.istad.iam.application.usecase.user.UserUseCaseSupport.activeUserRoles;

public final class GetUserUseCase {
    private final UserRepository users;
    private final AssignmentRepository assignments;
    private final Clock clock;

    public GetUserUseCase(UserRepository users, AssignmentRepository assignments, Clock clock) {
        this.users = users;
        this.assignments = assignments;
        this.clock = clock;
    }

    public UserResult execute(UUID userUuid) {
        User user = UseCaseSupport.require(users.findByUuid(userUuid), "User");
        return UserResult.from(user, activeUserRoles(user.getId(), assignments, clock));
    }

    public Optional<UUID> resolveUuid(String uuid, String username, String email, String name) {
        if (uuid != null) {
            try {
                return Optional.of(UUID.fromString(uuid));
            } catch (IllegalArgumentException ignored) {
                // Continue with the provider's other identity attributes.
            }
        }
        if (username != null) {
            var user = users.findByUsernameOrEmail(username);
            if (user.isPresent()) return user.map(User::getUuid);
        }
        if (email != null) {
            var user = users.findByEmail(email);
            if (user.isPresent()) return user.map(User::getUuid);
        }
        try {
            return Optional.of(UUID.fromString(name));
        } catch (IllegalArgumentException ignored) {
            return users.findByUsernameOrEmail(name).map(User::getUuid);
        }
    }
}
