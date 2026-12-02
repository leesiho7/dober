package com.example.demo.model.dto;

import com.example.demo.model.entity.Trader;

import java.time.Instant;

public record UserResponse(
    Long id,
    String userId,
    String displayName,
    Instant createdAt
) {

    public static UserResponse from(Trader trader) {
        return new UserResponse(
            trader.getId(),
            trader.getHandle(),
            trader.getDisplayName(),
            trader.getCreatedAt()
        );
    }
}
