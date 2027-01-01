package kh.edu.istad.iam.application.usecase.user;

import java.util.List;
import kh.edu.istad.iam.application.port.out.StoredSessionRepository;
import kh.edu.istad.iam.application.result.StoredSessionResult;

public final class StoredSessionUseCase {
    private final StoredSessionRepository sessions;

    public StoredSessionUseCase(StoredSessionRepository sessions) {
        this.sessions = sessions;
    }

    public List<StoredSessionResult> list() {
        return sessions.findAll();
    }

    public List<StoredSessionResult> forUser(String username) {
        return sessions.findByUsername(username);
    }

    public boolean terminateOwned(String username, String id) {
        return sessions.deleteByIdAndUsername(id, username);
    }

    public void terminate(String id) {
        sessions.deleteById(id);
    }

    public void terminateAll(String username) {
        sessions.deleteByUsername(username);
    }

    public void terminateOthers(String username) {
        sessions.deleteNonCurrent(username);
    }
}
