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

import java.time.Instant;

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
}
