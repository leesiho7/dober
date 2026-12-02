package com.example.demo.model.dto;

import com.example.demo.model.enums.ExchangeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Participation payload: the user's own read-only exchange API credentials (passphrase is OKX only).
 */
public record ParticipationRequest(
    @NotBlank @Size(max = 50) String userId,
    @NotNull ExchangeType exchange,
    @NotBlank @Size(max = 256) String apiKey,
    @NotBlank @Size(max = 256) String apiSecret,
    @Size(max = 256) String apiPassphrase
) {
    /** Never print credentials (request logging, exception messages, etc.). */
    @Override
    public String toString() {
        return "ParticipationRequest[userId=" + userId + ", exchange=" + exchange + ", credentials=***]";
    }
}
