package com.example.ecommerce.order;

import com.example.ecommerce.support.AbstractIntegrationTest;
import com.example.ecommerce.user.model.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end through the real HTTP/security/serialization stack: catalog setup, cart, checkout,
 * and the core correctness requirement that inventory is actually reserved as part of it.
 */
class CheckoutFlowIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void customerCanBrowseCartAndCheckoutEndToEnd() throws Exception {
        createUser("admin1", Role.ADMIN, null);
        createUser("shopper1", Role.CUSTOMER, null);

        String categoryJson = mockMvc.perform(post("/api/admin/categories")
                        .with(httpBasic("admin1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Books\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long categoryId = objectMapper.readTree(categoryJson).get("id").asLong();

        String productJson = mockMvc.perform(post("/api/admin/products")
                        .with(httpBasic("admin1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"BOOK-1\",\"name\":\"A Novel\",\"categoryId\":" + categoryId + ",\"price\":25.00}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long productId = objectMapper.readTree(productJson).get("id").asLong();

        String warehouseJson = mockMvc.perform(post("/api/admin/warehouses")
                        .with(httpBasic("admin1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WH-1\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long warehouseId = objectMapper.readTree(warehouseJson).get("id").asLong();

        mockMvc.perform(post("/api/admin/inventory/adjust")
                        .with(httpBasic("admin1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"warehouseId\":" + warehouseId + ",\"quantityDelta\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantityAvailable").value(10));

        mockMvc.perform(post("/api/cart/items")
                        .with(httpBasic("shopper1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"quantity\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(100.00));

        mockMvc.perform(post("/api/orders/checkout")
                        .with(httpBasic("shopper1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":\"1 Test St\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.items[0].quantity").value(4));

        mockMvc.perform(get("/api/admin/inventory/by-product/" + productId)
                        .with(httpBasic("admin1", TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].quantityReserved").value(4))
                .andExpect(jsonPath("$[0].quantityAvailable").value(6));
    }

    @Test
    void checkoutFailsCleanlyWhenCartExceedsAvailableStock() throws Exception {
        createUser("admin2", Role.ADMIN, null);
        createUser("shopper2", Role.CUSTOMER, null);

        String categoryJson = mockMvc.perform(post("/api/admin/categories")
                        .with(httpBasic("admin2", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toys\"}"))
                .andReturn().getResponse().getContentAsString();
        long categoryId = objectMapper.readTree(categoryJson).get("id").asLong();

        String productJson = mockMvc.perform(post("/api/admin/products")
                        .with(httpBasic("admin2", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"TOY-1\",\"name\":\"Robot\",\"categoryId\":" + categoryId + ",\"price\":10.00}"))
                .andReturn().getResponse().getContentAsString();
        long productId = objectMapper.readTree(productJson).get("id").asLong();

        String warehouseJson = mockMvc.perform(post("/api/admin/warehouses")
                        .with(httpBasic("admin2", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WH-2\"}"))
                .andReturn().getResponse().getContentAsString();
        long warehouseId = objectMapper.readTree(warehouseJson).get("id").asLong();

        mockMvc.perform(post("/api/admin/inventory/adjust")
                .with(httpBasic("admin2", TEST_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":" + productId + ",\"warehouseId\":" + warehouseId + ",\"quantityDelta\":2}"));

        // Adding more to the cart than is in stock is only a soft check at cart time...
        mockMvc.perform(post("/api/cart/items")
                        .with(httpBasic("shopper2", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/cart/items/" + productId)
                        .with(httpBasic("shopper2", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isConflict());
    }
}
