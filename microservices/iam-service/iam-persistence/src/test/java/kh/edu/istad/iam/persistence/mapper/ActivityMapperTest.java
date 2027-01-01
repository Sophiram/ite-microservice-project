package kh.edu.istad.iam.persistence.mapper;

import java.time.Instant;
import kh.edu.istad.iam.application.command.RecordAuditLogCommand;
import kh.edu.istad.iam.application.command.RecordLoginHistoryCommand;
import kh.edu.istad.iam.persistence.entity.UserSessionEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ActivityMapperTest {
    @Test
    void preservesGeneratedIdentifiersTimestampsAndFlags() {
        var mapper = new ActivityMapperImpl();
        var audit = mapper.toEntity(new RecordAuditLogCommand("READ", "sample", "item", "", null), Instant.EPOCH);
        assertNotNull(audit.getUuid());
        assertEquals(audit.getUuid(), mapper.toResult(audit).uuid());
        var login = mapper.toEntity(new RecordLoginHistoryCommand("sample", "FAILED", "127.0.0.1",
                null, null, null, "Unusual", true), Instant.EPOCH);
        assertNotNull(login.getUuid());
        assertTrue(mapper.toResult(login).suspicious());
        assertEquals(Instant.EPOCH, mapper.toResult(login).createdAt());
        var session = new UserSessionEntity();
        session.setCurrent(null);
        assertNull(mapper.toResult(session).current());
    }
}
