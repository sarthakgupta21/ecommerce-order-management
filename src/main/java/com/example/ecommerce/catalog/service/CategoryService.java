package com.example.ecommerce.catalog.service;

import com.example.ecommerce.catalog.model.Category;
import com.example.ecommerce.catalog.repo.CategoryRepository;
import com.example.ecommerce.catalog.repo.ProductRepository;

import com.example.ecommerce.catalog.dto.CategoryRequest;
import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<Category> findAll() {
        return categoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Category findById(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Category", id));
    }

    @Transactional
    public Category create(CategoryRequest request) {
        Category parent = resolveParent(request.parentCategoryId(), null);
        Category category = Category.builder()
                .name(request.name())
                .parentCategory(parent)
                .build();
        return categoryRepository.save(category);
    }

    @Transactional
    public Category update(Long id, CategoryRequest request) {
        Category category = findById(id);
        Category parent = resolveParent(request.parentCategoryId(), id);
        category.setName(request.name());
        category.setParentCategory(parent);
        return categoryRepository.save(category);
    }

    @Transactional
    public void delete(Long id) {
        Category category = findById(id);
        if (productRepository.existsByCategoryId(id)) {
            throw new ConflictException("Cannot delete a category that still has products assigned to it");
        }
        categoryRepository.delete(category);
    }

    private Category resolveParent(Long parentId, Long selfId) {
        if (parentId == null) {
            return null;
        }
        if (parentId.equals(selfId)) {
            throw new BadRequestException("A category cannot be its own parent");
        }
        return findById(parentId);
    }
}
