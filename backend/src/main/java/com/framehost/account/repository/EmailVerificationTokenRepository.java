package com.framehost.account.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.framehost.account.model.EmailVerificationToken;

@Repository
public class EmailVerificationTokenRepository {

    private final JdbcTemplate jdbcTemplate;

    public EmailVerificationTokenRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private final RowMapper<EmailVerificationToken> rowMapper
            = (rs, rowNum) -> new EmailVerificationToken(
                    rs.getObject("id", UUID.class),
                    rs.getObject("account_id", UUID.class),
                    rs.getString("token_hash"),
                    rs.getTimestamp("expires_at").toInstant(),
                    rs.getTimestamp("consumed_at") == null
                    ? null
                    : rs.getTimestamp("consumed_at").toInstant(),
                    rs.getTimestamp("created_at").toInstant()
            );

    public void save(UUID accountId, String tokenHash, Instant expiresAt) {

        // Generate a unique ID for this verification token.
        UUID tokenId = UUID.randomUUID();

        // Convert Instant into UTC OffsetDateTime.
        // PostgreSQL JDBC supports OffsetDateTime for TIMESTAMPTZ.
        OffsetDateTime databaseExpiry = OffsetDateTime.ofInstant(
                expiresAt,
                ZoneOffset.UTC
        );

        // Insert the verification token into the database.
        String sql = """
        INSERT INTO email_verification_tokens (
            id,
            account_id,
            token_hash,
            expires_at
        )
        VALUES (?, ?, ?, ?)
        """;

        // Insert the verification token into the database.
        jdbcTemplate.update(
                sql,
                tokenId,
                accountId,
                tokenHash,
                databaseExpiry
        );
    }

    public Optional<EmailVerificationToken> findByTokenHash(
            String tokenHash
    ) {
        String sql = """
                SELECT id, account_id, token_hash,
                       expires_at, consumed_at, created_at
                FROM email_verification_tokens
                WHERE token_hash = ?
                """;

        return jdbcTemplate.query(sql, rowMapper, tokenHash)
                .stream()
                .findFirst();
    }

    public boolean consumeToken(UUID tokenId) {
        String sql = """
                UPDATE email_verification_tokens
                SET consumed_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND consumed_at IS NULL
                  AND expires_at > CURRENT_TIMESTAMP
                """;

        return jdbcTemplate.update(sql, tokenId) == 1;
    }

    public void invalidateUnusedTokens(UUID accountId) {
        String sql = """
                UPDATE email_verification_tokens
                SET consumed_at = CURRENT_TIMESTAMP
                WHERE account_id = ?
                  AND consumed_at IS NULL
                """;

        jdbcTemplate.update(sql, accountId);
    }
}
