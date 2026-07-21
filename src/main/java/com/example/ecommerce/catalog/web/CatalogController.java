package com.example.ecommerce.catalog.web;

import com.example.ecommerce.catalog.Category;
import com.example.ecommerce.catalog.CategoryService;
import com.example.ecommerce.catalog.Product;
import com.example.ecommerce.catalog.ProductService;
import com.example.ecommerce.catalog.dto.CategoryResponse;
import com.example.ecommerce.catalog.dto.ProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Public, unauthenticated catalog browsing. */
@RestController
public class CatalogController {

    private final ProductService productService;
    private final CategoryService categoryService;

    public CatalogController(ProductService productService, CategoryService categoryService) {
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @GetMapping("/api/categories")
    public List<CategoryResponse> listCategories() {
        return categoryService.findAll().stream().map(CategoryResponse::from).toList();
    }

    @GetMapping("/api/categories/{id}")
    public CategoryResponse getCategory(@PathVariable Long id) {
        return CategoryResponse.from(categoryService.findById(id));
    }

    @GetMapping("/api/products")
    public Page<ProductResponse> listProducts(@RequestParam(required = false) Long categoryId, Pageable pageable) {
        return productService.browse(categoryId, pageable).map(ProductResponse::from);
    }

    @GetMapping("/api/products/{id}")
    public ProductResponse getProduct(@PathVariable Long id) {
        Product product = productService.findById(id);
        return ProductResponse.from(product);
    }
}
