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

@SpringBootTest
class EmailVerificationTokenRepositoryTest {

    @Autowired
    private EmailVerificationTokenRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID accountId;

    @BeforeEach
    public void setUp() {

        // Create a minimal parent table for the foreign key.
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS user_accounts (
                    id UUID PRIMARY KEY
                )
                """);

        // Create the verification token table.
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS email_verification_tokens (
                    id UUID PRIMARY KEY,
                    account_id UUID NOT NULL,
                    token_hash VARCHAR(64) NOT NULL UNIQUE,
                    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                    consumed_at TIMESTAMP WITH TIME ZONE,
                    created_at TIMESTAMP WITH TIME ZONE
                        NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    FOREIGN KEY (account_id)
                        REFERENCES user_accounts(id)
                        ON DELETE CASCADE
                )
                """);

        // Clear existing test records.
        jdbcTemplate.update("DELETE FROM email_verification_tokens");
        jdbcTemplate.update("DELETE FROM user_accounts");

        // Generate a fresh account ID.
        accountId = UUID.randomUUID();

        // Insert the parent account required by the foreign key.
        jdbcTemplate.update(
                "INSERT INTO user_accounts (id) VALUES (?)",
                accountId
        );
    }

    @Test
    void shouldSaveAndFindTokenByHash() {

        // Arrange
        String tokenHash = "a".repeat(64);
        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);

        // Act
        repository.save(accountId, tokenHash, expiresAt);

        var result = repository.findByTokenHash(tokenHash);

        // Assert
        assertTrue(result.isPresent());
        assertEquals(accountId, result.get().accountId());
        assertEquals(tokenHash, result.get().tokenHash());
        assertNull(result.get().consumedAt());
        // H2 may round timestamps to the nearest microsecond.
        // Allow a maximum difference of one microsecond.
        Instant actualExpiresAt = result.get().expiresAt();

        assertTrue(
                java.time.Duration.between(expiresAt, actualExpiresAt)
                        .abs()
                        .compareTo(java.time.Duration.of(1, ChronoUnit.MICROS)) <= 0
        );
    }

    @Test
    void shouldReturnEmptyWhenTokenDoesNotExist() {

        // Act
        var result = repository.findByTokenHash("b".repeat(64));

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldConsumeValidUnusedToken() {

        // Arrange
        String tokenHash = "c".repeat(64);

        repository.save(
                accountId,
                tokenHash,
                Instant.now().plus(30, ChronoUnit.MINUTES)
        );

        var token = repository.findByTokenHash(tokenHash).orElseThrow();

        // Act
        boolean consumed = repository.consumeToken(token.id());

        // Assert
        assertTrue(consumed);

        var updatedToken = repository.findByTokenHash(tokenHash).orElseThrow();

        assertNotNull(updatedToken.consumedAt());
    }

    @Test
    void shouldNotConsumeTokenTwice() {

        // Arrange
        String tokenHash = "d".repeat(64);

        repository.save(
                accountId,
                tokenHash,
                Instant.now().plus(30, ChronoUnit.MINUTES)
        );

        var token = repository.findByTokenHash(tokenHash).orElseThrow();

        // Act and Assert
        assertTrue(repository.consumeToken(token.id()));

        // A consumed token must not be consumed again.
        assertFalse(repository.consumeToken(token.id()));
    }

    @Test
    void shouldInvalidateAllUnusedTokensForAccount() {

        // Arrange
        String firstHash = "e".repeat(64);
        String secondHash = "f".repeat(64);

        Instant expiresAt = Instant.now().plus(30, ChronoUnit.MINUTES);

        repository.save(accountId, firstHash, expiresAt);
        repository.save(accountId, secondHash, expiresAt);

        // Act
        repository.invalidateUnusedTokens(accountId);

        // Assert
        var firstToken = repository.findByTokenHash(firstHash).orElseThrow();
        var secondToken = repository.findByTokenHash(secondHash).orElseThrow();

        assertNotNull(firstToken.consumedAt());
        assertNotNull(secondToken.consumedAt());
    }
}
