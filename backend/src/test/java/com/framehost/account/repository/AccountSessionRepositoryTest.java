package com.framehost.account.repository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.framehost.account.model.AccountSession;

@SpringBootTest
class AccountSessionRepositoryTest {

    @Autowired
    private AccountSessionRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID accountId;

    @BeforeEach
    public void setUp() {

        // Create the parent account table required by the foreign key.
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS user_accounts (
                    id UUID PRIMARY KEY
                )
                """);

        // Create the account session table.
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS account_sessions (
                    id UUID PRIMARY KEY,
                    account_id UUID NOT NULL,
                    token_hash VARCHAR(64) NOT NULL UNIQUE,
                    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                    revoked_at TIMESTAMP WITH TIME ZONE,
                    last_used_at TIMESTAMP WITH TIME ZONE,
                    created_at TIMESTAMP WITH TIME ZONE
                        NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY (account_id)
                        REFERENCES user_accounts(id)
                        ON DELETE CASCADE
                )
                """);

        // Clear previous test records.
        jdbcTemplate.update("DELETE FROM account_sessions");
        jdbcTemplate.update("DELETE FROM user_accounts");

        // Generate a fresh account ID.
        accountId = UUID.randomUUID();

        // Insert the parent account.
        jdbcTemplate.update(
                "INSERT INTO user_accounts (id) VALUES (?)",
                accountId
        );
    }

    @Test
    void shouldSaveAndFindSessionByTokenHash() {

        // Arrange
        String tokenHash = "a".repeat(64);
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS);

        // Act
        AccountSession savedSession = repository.save(
                accountId,
                tokenHash,
                expiresAt
        );

        var result = repository.findByTokenHash(tokenHash);

        // Assert
        assertTrue(result.isPresent());

        AccountSession session = result.orElseThrow();

        assertEquals(savedSession.id(), session.id());
        assertEquals(accountId, session.accountId());
        assertEquals(tokenHash, session.tokenHash());

        assertNull(session.revokedAt());
        assertNull(session.lastUsedAt());
        assertNotNull(session.createdAt());

        // H2 may round timestamps to the nearest microsecond.
        assertTrue(
                java.time.Duration.between(
                        expiresAt,
                        session.expiresAt()
                ).abs().compareTo(
                        java.time.Duration.of(1, ChronoUnit.MICROS)
                ) <= 0
        );
    }

    @Test
    void shouldReturnEmptyWhenSessionDoesNotExist() {

        // Act
        var result = repository.findByTokenHash("b".repeat(64));

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldFindSessionById() {

        // Arrange
        String tokenHash = "c".repeat(64);

        AccountSession savedSession = repository.save(
                accountId,
                tokenHash,
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        // Act
        var result = repository.findById(savedSession.id());

        // Assert
        assertTrue(result.isPresent());
        assertEquals(savedSession.id(), result.orElseThrow().id());
    }

    @Test
    void shouldRevokeActiveSession() {

        // Arrange
        String tokenHash = "d".repeat(64);

        AccountSession session = repository.save(
                accountId,
                tokenHash,
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        // Act
        boolean revoked = repository.revokeSession(session.id());

        // Assert
        assertTrue(revoked);

        AccountSession updatedSession = repository
                .findByTokenHash(tokenHash)
                .orElseThrow();

        assertNotNull(updatedSession.revokedAt());
    }

    @Test
    void shouldNotRevokeSessionTwice() {

        // Arrange
        AccountSession session = repository.save(
                accountId,
                "e".repeat(64),
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        // Act and Assert
        assertTrue(repository.revokeSession(session.id()));

        // Already revoked sessions cannot be revoked again.
        assertFalse(repository.revokeSession(session.id()));
    }

    @Test
    void shouldUpdateLastUsedForActiveSession() {

        // Arrange
        AccountSession session = repository.save(
                accountId,
                "f".repeat(64),
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        // Act
        boolean updated = repository.updateLastUsed(session.id());

        // Assert
        assertTrue(updated);

        AccountSession updatedSession = repository
                .findById(session.id())
                .orElseThrow();

        assertNotNull(updatedSession.lastUsedAt());
    }

    @Test
    void shouldRevokeAllActiveSessionsForAccount() {

        // Arrange
        AccountSession firstSession = repository.save(
                accountId,
                "1".repeat(64),
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        AccountSession secondSession = repository.save(
                accountId,
                "2".repeat(64),
                Instant.now().plus(1, ChronoUnit.DAYS)
        );

        // Act
        int revokedCount = repository.revokeAllSessions(accountId);

        // Assert
        assertEquals(2, revokedCount);

        AccountSession updatedFirst = repository
                .findById(firstSession.id())
                .orElseThrow();

        AccountSession updatedSecond = repository
                .findById(secondSession.id())
                .orElseThrow();

        assertNotNull(updatedFirst.revokedAt());
        assertNotNull(updatedSecond.revokedAt());
    }
}
