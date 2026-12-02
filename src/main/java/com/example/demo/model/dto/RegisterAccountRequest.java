package com.example.demo.model.dto;

import com.example.demo.model.enums.ExchangeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to link a trader's single read-only exchange account for a season.
 */
public record RegisterAccountRequest(
    @NotBlank @Size(max = 50) String traderHandle,
    @Size(max = 80) String displayName,
    @NotNull ExchangeType exchange,
    @NotBlank @Size(max = 256) String apiKey,
    @NotBlank @Size(max = 256) String apiSecret,
    @Size(max = 256) String apiPassphrase,
    Long seasonId
) {
}
