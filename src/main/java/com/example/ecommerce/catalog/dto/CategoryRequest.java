package com.example.ecommerce.catalog.dto;

import jakarta.validation.constraints.NotBlank;

public record CategoryRequest(
        @NotBlank String name,
        Long parentCategoryId
) {
}
