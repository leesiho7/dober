package com.example.demo.model.dto;

import com.example.demo.model.entity.Trader;

import java.time.Instant;

public record UserResponse(
    Long id,
    String userId,
    String displayName,
    Instant createdAt,
    /** Private token that unlocks the user's own asset view; only returned once, at signup. */
    String viewToken
) {

    public static UserResponse from(Trader trader) {
        return new UserResponse(
            trader.getId(),
            trader.getHandle(),
            trader.getDisplayName(),
            trader.getCreatedAt(),
            null
        );
    }

    public static UserResponse created(Trader trader, String viewToken) {
        return new UserResponse(
            trader.getId(),
            trader.getHandle(),
            trader.getDisplayName(),
            trader.getCreatedAt(),
            viewToken
        );
    }
}
