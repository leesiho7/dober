package com.example.demo.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Platform participant who registers one read-only exchange account per season.
 */
@Entity
@Table(name = "traders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trader {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String handle;

    @Column(nullable = false, length = 80)
    private String displayName;

    @Column(length = 255)
    private String passwordHash;

    /** SHA-256 (hex) of the private view token issued at signup; the raw token is never stored. */
    @Column(length = 64)
    private String viewTokenHash;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Trader(String handle, String displayName) {
        this(handle, displayName, null);
    }

    public Trader(String handle, String displayName, String passwordHash) {
        this.handle = handle;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void updateDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /** Issues a new random view token, stores only its hash and returns the raw token (shown to the user once). */
    public String issueViewToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        this.viewTokenHash = sha256Hex(token);
        return token;
    }

    public boolean matchesViewToken(String token) {
        if (token == null || token.isBlank() || viewTokenHash == null) {
            return false;
        }
        return MessageDigest.isEqual(
            viewTokenHash.getBytes(StandardCharsets.UTF_8),
            sha256Hex(token.trim()).getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
