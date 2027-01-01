package kh.edu.istad.iam.persistence.mapper;

import java.time.Instant;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.application.result.AuditLogResult;
import kh.edu.istad.iam.application.result.LoginHistoryResult;
import kh.edu.istad.iam.application.result.StoredSessionResult;
import kh.edu.istad.iam.persistence.entity.AuditLogEntity;
import kh.edu.istad.iam.persistence.entity.LoginHistoryEntity;
import kh.edu.istad.iam.persistence.entity.UserSessionEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface ActivityMapper {
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    AuditLogEntity toEntity(RecordAuditLogCommand command, Instant createdAt);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "uuid", ignore = true)
    LoginHistoryEntity toEntity(RecordLoginHistoryCommand command, Instant createdAt);

    AuditLogResult toResult(AuditLogEntity entity);
    LoginHistoryResult toResult(LoginHistoryEntity entity);
    StoredSessionResult toResult(UserSessionEntity entity);
}
