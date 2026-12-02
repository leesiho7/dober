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

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Competition season definition (e.g. 2026-12 Season 1 with a fixed $50 seed).
 */
@Entity
@Table(name = "seasons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Season {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal initialSeedUsdt;

    @Column(nullable = false)
    private Instant startsAt;

    @Column(nullable = false)
    private Instant endsAt;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    public Season(String code, String name, BigDecimal initialSeedUsdt, Instant startsAt, Instant endsAt, boolean active) {
        this.code = code;
        this.name = name;
        this.initialSeedUsdt = initialSeedUsdt;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.active = active;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
