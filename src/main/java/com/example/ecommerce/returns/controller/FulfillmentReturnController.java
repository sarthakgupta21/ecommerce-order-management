package com.example.ecommerce.returns.controller;


import com.example.ecommerce.returns.service.ReturnService;
import com.example.ecommerce.returns.dto.ReturnRequestResponse;
import com.example.ecommerce.user.model.AppUserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Warehouse-staff / admin: review pending return requests. */
@RestController
@RequestMapping("/api/fulfillment/returns")
public class FulfillmentReturnController {

    private final ReturnService returnService;

    public FulfillmentReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @GetMapping
    public List<ReturnRequestResponse> pending() {
        return returnService.findPending().stream().map(ReturnRequestResponse::from).toList();
    }

    @PostMapping("/{id}/approve")
    public ReturnRequestResponse approve(@AuthenticationPrincipal AppUserDetails principal, @PathVariable Long id) {
        var returnRequest = returnService.approve(id, principal.getUserId(), principal.getRole(), principal.getUser().getWarehouseId());
        return ReturnRequestResponse.from(returnRequest);
    }

    @PostMapping("/{id}/reject")
    public ReturnRequestResponse reject(@AuthenticationPrincipal AppUserDetails principal, @PathVariable Long id) {
        var returnRequest = returnService.reject(id, principal.getUserId(), principal.getRole(), principal.getUser().getWarehouseId());
        return ReturnRequestResponse.from(returnRequest);
    }
}
