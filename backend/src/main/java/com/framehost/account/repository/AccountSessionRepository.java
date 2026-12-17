package com.framehost.account.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.framehost.account.model.AccountSession;

// Handles database operations for account sessions.
@Repository
public class AccountSessionRepository {

    private final JdbcTemplate jdbcTemplate;

    public AccountSessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Maps database rows into AccountSession objects.
    private final RowMapper<AccountSession> sessionRowMapper
            = (rs, rowNum) -> new AccountSession(
                    rs.getObject("id", UUID.class),
                    rs.getObject("account_id", UUID.class),
                    rs.getString("token_hash"),
                    rs.getTimestamp("expires_at").toInstant(),
                    rs.getTimestamp("revoked_at") == null
                    ? null
                    : rs.getTimestamp("revoked_at").toInstant(),
                    rs.getTimestamp("last_used_at") == null
                    ? null
                    : rs.getTimestamp("last_used_at").toInstant(),
                    rs.getTimestamp("created_at").toInstant()
            );

    // Creates a new account session.
    public AccountSession save(
            UUID accountId,
            String tokenHash,
            Instant expiresAt
    ) {
        UUID sessionId = UUID.randomUUID();

        String sql = """
                INSERT INTO account_sessions (
                    id,
                    account_id,
                    token_hash,
                    expires_at
                )
                VALUES (?, ?, ?, ?)
                """;

        jdbcTemplate.update(
                sql,
                sessionId,
                accountId,
                tokenHash,
                Timestamp.from(expiresAt)
        );

        return findById(sessionId)
                .orElseThrow(() -> new IllegalStateException(
                        "Account session could not be retrieved after creation."
                ));
    }

    // Finds a session using its hashed token.
    public Optional<AccountSession> findByTokenHash(String tokenHash) {

        String sql = """
                SELECT id, account_id, token_hash,
                       expires_at, revoked_at,
                       last_used_at, created_at
                FROM account_sessions
                WHERE token_hash = ?
                """;

        return jdbcTemplate.query(
                sql,
                sessionRowMapper,
                tokenHash
        ).stream().findFirst();
    }

    // Finds a session using its ID.
    public Optional<AccountSession> findById(UUID sessionId) {

        String sql = """
                SELECT id, account_id, token_hash,
                       expires_at, revoked_at,
                       last_used_at, created_at
                FROM account_sessions
                WHERE id = ?
                """;

        return jdbcTemplate.query(
                sql,
                sessionRowMapper,
                sessionId
        ).stream().findFirst();
    }

    // Revokes a session if it has not already been revoked.
    public boolean revokeSession(UUID sessionId) {

        String sql = """
                UPDATE account_sessions
                SET revoked_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND revoked_at IS NULL
                """;

        return jdbcTemplate.update(sql, sessionId) == 1;
    }

    // Updates the last-used timestamp of an active session.
    public boolean updateLastUsed(UUID sessionId) {

        String sql = """
                UPDATE account_sessions
                SET last_used_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND revoked_at IS NULL
                  AND expires_at > CURRENT_TIMESTAMP
                """;

        return jdbcTemplate.update(sql, sessionId) == 1;
    }

    // Revokes all active sessions belonging to an account.
    public int revokeAllSessions(UUID accountId) {

        String sql = """
                UPDATE account_sessions
                SET revoked_at = CURRENT_TIMESTAMP
                WHERE account_id = ?
                  AND revoked_at IS NULL
                  AND expires_at > CURRENT_TIMESTAMP
                """;

        return jdbcTemplate.update(sql, accountId);
    }
}
