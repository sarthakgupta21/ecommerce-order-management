package com.example.ecommerce.fulfillment.controller;


import com.example.ecommerce.common.exception.BadRequestException;
import com.example.ecommerce.fulfillment.service.ShipmentService;
import com.example.ecommerce.fulfillment.dto.ShipmentResponse;
import com.example.ecommerce.fulfillment.dto.UpdateShipmentStatusRequest;
import com.example.ecommerce.user.model.AppUserDetails;
import com.example.ecommerce.user.model.Role;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/fulfillment")
public class FulfillmentController {

    private final ShipmentService shipmentService;

    public FulfillmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    /** Warehouse staff always see their own warehouse's queue; admins must specify one. */
    @GetMapping("/queue")
    public List<ShipmentResponse> queue(@AuthenticationPrincipal AppUserDetails principal,
                                         @RequestParam(required = false) Long warehouseId) {
        Long effectiveWarehouseId = principal.getRole() == Role.WAREHOUSE_STAFF
                ? principal.getUser().getWarehouseId()
                : warehouseId;
        if (effectiveWarehouseId == null) {
            throw new BadRequestException("warehouseId query parameter is required for admins");
        }
        return shipmentService.queueForWarehouse(effectiveWarehouseId).stream().map(ShipmentResponse::from).toList();
    }

    @PatchMapping("/shipments/{id}/status")
    public ShipmentResponse updateStatus(@AuthenticationPrincipal AppUserDetails principal,
                                          @PathVariable Long id,
                                          @Valid @RequestBody UpdateShipmentStatusRequest request) {
        var shipment = shipmentService.advanceStatus(id, request.status(), principal.getUserId(), principal.getRole(),
                principal.getUser().getWarehouseId());
        return ShipmentResponse.from(shipment);
    }
}
