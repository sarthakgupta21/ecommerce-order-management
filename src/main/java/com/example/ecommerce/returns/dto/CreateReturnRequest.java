package com.example.ecommerce.returns.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateReturnRequest(@NotBlank String reason) {
}
