package com.example.ecommerce.returns;

import com.example.ecommerce.support.AbstractIntegrationTest;
import com.example.ecommerce.user.model.Role;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Places an order, waits out the async fulfillment-routing pipeline (shipment creation happens
 * after checkout's HTTP response, so this polls rather than assuming it's instantaneous), walks
 * the shipment to DELIVERED, then exercises the full return -> approve -> refund -> restock path.
 */
class ReturnsFlowIT extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullOrderLifecycleThroughReturnAndRefund() throws Exception {
        createUser("radmin", Role.ADMIN, null);
        createUser("rcust", Role.CUSTOMER, null);

        String categoryJson = doPost("/api/admin/categories", "radmin", "{\"name\":\"Home\"}");
        long categoryId = objectMapper.readTree(categoryJson).get("id").asLong();

        String productJson = doPost("/api/admin/products", "radmin",
                "{\"sku\":\"HOME-1\",\"name\":\"Lamp\",\"categoryId\":" + categoryId + ",\"price\":30.00}");
        long productId = objectMapper.readTree(productJson).get("id").asLong();

        String warehouseJson = doPost("/api/admin/warehouses", "radmin", "{\"name\":\"WH-R\"}");
        long warehouseId = objectMapper.readTree(warehouseJson).get("id").asLong();

        createUser("rstaff", Role.WAREHOUSE_STAFF, warehouseId);

        doPost("/api/admin/inventory/adjust", "radmin",
                "{\"productId\":" + productId + ",\"warehouseId\":" + warehouseId + ",\"quantityDelta\":5}");

        doPost("/api/cart/items", "rcust", "{\"productId\":" + productId + ",\"quantity\":1}");
        String orderJson = doPost("/api/orders/checkout", "rcust", "{\"shippingAddress\":\"1 Return St\"}");
        long orderId = objectMapper.readTree(orderJson).get("id").asLong();
        long orderItemId = objectMapper.readTree(orderJson).get("items").get(0).get("id").asLong();

        long shipmentId = await().atMost(Duration.ofSeconds(10)).until(
                () -> {
                    String queueJson = mockMvc.perform(get("/api/fulfillment/queue?warehouseId=" + warehouseId)
                                    .with(httpBasic("rstaff", TEST_PASSWORD)))
                            .andReturn().getResponse().getContentAsString();
                    JsonNode queue = objectMapper.readTree(queueJson);
                    return queue.isEmpty() ? null : queue.get(0).get("id").asLong();
                },
                java.util.Objects::nonNull);

        mockMvc.perform(patch("/api/fulfillment/shipments/" + shipmentId + "/status")
                        .with(httpBasic("rstaff", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PACKED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/fulfillment/shipments/" + shipmentId + "/status")
                        .with(httpBasic("rstaff", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/fulfillment/shipments/" + shipmentId + "/status")
                        .with(httpBasic("rstaff", TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId).with(httpBasic("rcust", TEST_PASSWORD)))
                .andExpect(jsonPath("$.status").value("DELIVERED"));

        String returnJson = doPost("/api/orders/" + orderId + "/items/" + orderItemId + "/return", "rcust",
                "{\"reason\":\"Wrong color\"}");
        long returnRequestId = objectMapper.readTree(returnJson).get("id").asLong();

        mockMvc.perform(post("/api/fulfillment/returns/" + returnRequestId + "/approve")
                        .with(httpBasic("rstaff", TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUNDED"));

        mockMvc.perform(get("/api/orders/" + orderId).with(httpBasic("rcust", TEST_PASSWORD)))
                .andExpect(jsonPath("$.status").value("RETURNED"));

        mockMvc.perform(get("/api/admin/inventory/by-warehouse/" + warehouseId)
                        .with(httpBasic("radmin", TEST_PASSWORD)))
                .andExpect(jsonPath("$[0].quantityOnHand").value(5))
                .andExpect(jsonPath("$[0].quantityReserved").value(0));
    }

    private String doPost(String url, String username, String body) throws Exception {
        return mockMvc.perform(post(new java.net.URI(url))
                        .with(httpBasic(username, TEST_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn().getResponse().getContentAsString();
    }
}
