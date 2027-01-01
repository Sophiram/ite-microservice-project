package kh.edu.istad.iam.persistence.repository;

import java.util.List;
import kh.edu.istad.iam.persistence.entity.UserSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface JpaUserSessionRepository extends JpaRepository<UserSessionEntity, String> {
    List<UserSessionEntity> findByUsernameOrderByCreatedAtDesc(String username);
    List<UserSessionEntity> findAllByOrderByCreatedAtDesc();
    void deleteByUsername(String username);

    @Modifying
    @Query("delete from UserSessionEntity s where s.id = :id and s.username = :username")
    int deleteByIdAndUsername(String id, String username);
}
