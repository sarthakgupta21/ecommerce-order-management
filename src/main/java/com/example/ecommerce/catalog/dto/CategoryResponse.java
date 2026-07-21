package com.example.ecommerce.catalog.dto;

import com.example.ecommerce.catalog.model.Category;

public record CategoryResponse(
        Long id,
        String name,
        Long parentCategoryId,
        String parentCategoryName
) {
    public static CategoryResponse from(Category category) {
        Category parent = category.getParentCategory();
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                parent != null ? parent.getId() : null,
                parent != null ? parent.getName() : null
        );
    }
}
