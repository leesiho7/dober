package com.example.demo.model.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record CreateSeasonRequest(
    @NotBlank @Size(max = 40) String code,
    @NotBlank @Size(max = 100) String name,
    @NotNull @DecimalMin("1.00") BigDecimal initialSeedUsdt,
    @NotNull Instant startsAt,
    @NotNull Instant endsAt,
    boolean active
) {
}
