package kh.edu.istad.iam.application.port.out;

import java.util.List;
import kh.edu.istad.iam.application.result.StoredSessionResult;

public interface StoredSessionRepository {
    List<StoredSessionResult> findAll();
    List<StoredSessionResult> findByUsername(String username);
    void deleteById(String id);
    boolean deleteByIdAndUsername(String id, String username);
    void deleteByUsername(String username);
    void deleteNonCurrent(String username);
}
