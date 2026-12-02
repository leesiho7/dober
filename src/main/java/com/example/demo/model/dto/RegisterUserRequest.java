package com.example.demo.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
    @NotBlank @Size(min = 3, max = 50) String userId,
    @NotBlank @Size(min = 4, max = 72) String password
) {
}
