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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies role boundaries and cross-customer ownership checks across the API surface. */
class RbacIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/warehouses")).andExpect(status().isUnauthorized());
    }

    @Test
    void customerCannotAccessAdminEndpoints() throws Exception {
        createUser("cust1", Role.CUSTOMER, null);

        mockMvc.perform(post("/api/admin/categories")
                        .with(httpBasic("cust1", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotAccessFulfillmentEndpoints() throws Exception {
        createUser("cust2", Role.CUSTOMER, null);

        mockMvc.perform(get("/api/fulfillment/queue?warehouseId=1")
                        .with(httpBasic("cust2", TEST_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void warehouseStaffCannotAccessAdminEndpoints() throws Exception {
        createUser("staff1", Role.WAREHOUSE_STAFF, null);

        mockMvc.perform(get("/api/admin/warehouses")
                        .with(httpBasic("staff1", TEST_PASSWORD)))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotViewAnotherCustomersOrder() throws Exception {
        createUser("admin3", Role.ADMIN, null);
        createUser("owner", Role.CUSTOMER, null);
        createUser("intruder", Role.CUSTOMER, null);

        String categoryJson = mockMvc.perform(post("/api/admin/categories")
                        .with(httpBasic("admin3", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Gadgets\"}"))
                .andReturn().getResponse().getContentAsString();
        long categoryId = objectMapper.readTree(categoryJson).get("id").asLong();

        String productJson = mockMvc.perform(post("/api/admin/products")
                        .with(httpBasic("admin3", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"GAD-1\",\"name\":\"Gadget\",\"categoryId\":" + categoryId + ",\"price\":15.00}"))
                .andReturn().getResponse().getContentAsString();
        long productId = objectMapper.readTree(productJson).get("id").asLong();

        String warehouseJson = mockMvc.perform(post("/api/admin/warehouses")
                        .with(httpBasic("admin3", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"WH-3\"}"))
                .andReturn().getResponse().getContentAsString();
        long warehouseId = objectMapper.readTree(warehouseJson).get("id").asLong();

        mockMvc.perform(post("/api/admin/inventory/adjust")
                .with(httpBasic("admin3", TEST_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":" + productId + ",\"warehouseId\":" + warehouseId + ",\"quantityDelta\":5}"));

        mockMvc.perform(post("/api/cart/items")
                .with(httpBasic("owner", TEST_PASSWORD))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":" + productId + ",\"quantity\":1}"));

        String orderJson = mockMvc.perform(post("/api/orders/checkout")
                        .with(httpBasic("owner", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shippingAddress\":\"1 Owner St\"}"))
                .andReturn().getResponse().getContentAsString();
        long orderId = objectMapper.readTree(orderJson).get("id").asLong();

        mockMvc.perform(get("/api/orders/" + orderId).with(httpBasic("owner", TEST_PASSWORD)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/" + orderId).with(httpBasic("intruder", TEST_PASSWORD)))
                .andExpect(status().isForbidden());
    }
}
