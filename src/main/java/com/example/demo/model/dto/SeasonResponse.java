package com.example.demo.model.dto;

import com.example.demo.model.entity.Season;

import java.math.BigDecimal;
import java.time.Instant;

public record SeasonResponse(
    Long id,
    String code,
    String name,
    BigDecimal initialSeedUsdt,
    Instant startsAt,
    Instant endsAt,
    boolean active
) {
    public static SeasonResponse from(Season season) {
        return new SeasonResponse(
            season.getId(),
            season.getCode(),
            season.getName(),
            season.getInitialSeedUsdt(),
            season.getStartsAt(),
            season.getEndsAt(),
            season.isActive()
        );
    }
}
