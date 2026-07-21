package com.example.ecommerce.warehouse;

import com.example.ecommerce.warehouse.model.InventoryItem;
import com.example.ecommerce.warehouse.model.Warehouse;
import com.example.ecommerce.warehouse.repo.InventoryItemRepository;
import com.example.ecommerce.warehouse.repo.WarehouseRepository;
import com.example.ecommerce.warehouse.service.InventoryService;

import com.example.ecommerce.catalog.model.Category;
import com.example.ecommerce.catalog.repo.CategoryRepository;
import com.example.ecommerce.catalog.model.Product;
import com.example.ecommerce.catalog.repo.ProductRepository;
import com.example.ecommerce.common.exception.ConflictException;
import com.example.ecommerce.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the core correctness requirement: under concurrent purchase attempts, the same unit
 * of stock can never be reserved twice, and exactly as many requests succeed as there is stock
 * available - no oversell, no lost updates.
 */
class InventoryConcurrencyIT extends AbstractIntegrationTest {

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private InventoryItemRepository inventoryItemRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private WarehouseRepository warehouseRepository;

    @Test
    void concurrentReservationsNeverOversellAvailableStock() throws Exception {
        Category category = categoryRepository.save(Category.builder().name("Concurrency Test Category").build());
        Product product = productRepository.save(Product.builder()
                .sku("CONC-" + System.nanoTime())
                .name("Concurrency Test Product")
                .category(category)
                .price(BigDecimal.TEN)
                .active(true)
                .build());
        Warehouse warehouse = warehouseRepository.save(Warehouse.builder().name("Concurrency Test Warehouse").active(true).build());

        int availableStock = 15;
        int concurrentRequests = 30;

        inventoryItemRepository.save(InventoryItem.builder()
                .product(product)
                .warehouse(warehouse)
                .quantityOnHand(availableStock)
                .quantityReserved(0)
                .build());

        ExecutorService executor = Executors.newFixedThreadPool(concurrentRequests);
        CountDownLatch readyLatch = new CountDownLatch(concurrentRequests);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < concurrentRequests; i++) {
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await();
                    inventoryService.reserveAcrossWarehouses(product.getId(), 1);
                    succeeded.incrementAndGet();
                } catch (ConflictException e) {
                    rejected.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        readyLatch.await(5, TimeUnit.SECONDS);
        startLatch.countDown();
        for (Future<?> future : futures) {
            future.get(30, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertThat(succeeded.get()).isEqualTo(availableStock);
        assertThat(rejected.get()).isEqualTo(concurrentRequests - availableStock);

        InventoryItem finalState = inventoryItemRepository.findByProductIdAndWarehouseId(product.getId(), warehouse.getId())
                .orElseThrow();
        assertThat(finalState.getQuantityOnHand()).isEqualTo(availableStock);
        assertThat(finalState.getQuantityReserved()).isEqualTo(availableStock);
        assertThat(finalState.getQuantityAvailable()).isZero();
    }
}
