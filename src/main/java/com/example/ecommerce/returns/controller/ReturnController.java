package com.example.ecommerce.returns.controller;

import com.example.ecommerce.returns.service.ReturnService;
import com.example.ecommerce.returns.dto.CreateReturnRequest;
import com.example.ecommerce.returns.dto.ReturnRequestResponse;
import com.example.ecommerce.user.model.AppUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Customer-facing: request a return on a delivered order's item. */
@RestController
public class ReturnController {

    private final ReturnService returnService;

    public ReturnController(ReturnService returnService) {
        this.returnService = returnService;
    }

    @PostMapping("/api/orders/{orderId}/items/{itemId}/return")
    public ResponseEntity<ReturnRequestResponse> requestReturn(@AuthenticationPrincipal AppUserDetails principal,
                                                                @PathVariable Long itemId,
                                                                @Valid @RequestBody CreateReturnRequest request) {
        var returnRequest = returnService.request(principal.getUserId(), itemId, request.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(ReturnRequestResponse.from(returnRequest));
    }
}
