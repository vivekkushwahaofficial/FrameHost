package com.framehost.account.repository;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import com.framehost.account.model.Account;
import com.framehost.account.model.AccountStatus;

// Handles database operations for registered accounts.
@Repository
public class AccountRepository {

    private final JdbcTemplate jdbcTemplate;

    // Inject Spring's JDBC database access utility.
    public AccountRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // Convert database rows into Account objects.
    private final RowMapper<Account> accountRowMapper = (rs, rowNum)
            -> new Account(
                    rs.getObject("id", UUID.class),
                    rs.getString("email"),
                    rs.getString("password_hash"),
                    rs.getString("display_name"),
                    AccountStatus.valueOf(rs.getString("account_status")),
                    rs.getTimestamp("email_verified_at") == null
                    ? null
                    : rs.getTimestamp("email_verified_at").toInstant(),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant()
            );

    // Normalize email consistently before database operations.
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // Find an account using its email address.
    public Optional<Account> findByEmail(String email) {

        String sql = """
                SELECT id, email, password_hash, display_name,
                       account_status, email_verified_at,
                       created_at, updated_at
                FROM user_accounts
                WHERE email = ?
                """;

        return jdbcTemplate.query(
                sql,
                accountRowMapper,
                normalizeEmail(email)
        ).stream().findFirst();
    }

    // Find an account using its unique identifier.
    public Optional<Account> findById(UUID accountId) {

        String sql = """
                SELECT id, email, password_hash, display_name,
                       account_status, email_verified_at,
                       created_at, updated_at
                FROM user_accounts
                WHERE id = ?
                """;

        return jdbcTemplate.query(
                sql,
                accountRowMapper,
                accountId
        ).stream().findFirst();
    }

    // Check whether an email address is already registered.
    public boolean existsByEmail(String email) {

        String sql = """
                SELECT EXISTS (
                    SELECT 1
                    FROM user_accounts
                    WHERE email = ?
                )
                """;

        Boolean exists = jdbcTemplate.queryForObject(
                sql,
                Boolean.class,
                normalizeEmail(email)
        );

        return Boolean.TRUE.equals(exists);
    }

    // Insert a new account with pending verification status.
    public Account insertPendingAccount(
            String email,
            String passwordHash,
            String displayName
    ) {

        UUID accountId = UUID.randomUUID();

        String sql = """
                INSERT INTO user_accounts (
                    id,
                    email,
                    password_hash,
                    display_name,
                    account_status
                )
                VALUES (?, ?, ?, ?, ?)
                """;

        jdbcTemplate.update(
                sql,
                accountId,
                normalizeEmail(email),
                passwordHash,
                displayName.trim(),
                AccountStatus.PENDING.name()
        );

        // Retrieve database-generated timestamps.
        return findById(accountId)
                .orElseThrow(()
                        -> new IllegalStateException(
                                "Account could not be retrieved after creation."
                        )
                );
    }

    // Activate an account only if it is still pending verification.
    public boolean activatePendingAccount(UUID accountId) {

        String sql = """
                UPDATE user_accounts
                SET account_status = ?,
                    email_verified_at = CURRENT_TIMESTAMP,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND account_status = ?
                """;

        return jdbcTemplate.update(
                sql,
                AccountStatus.ACTIVE.name(),
                accountId,
                AccountStatus.PENDING.name()
        ) == 1;
    }

}
