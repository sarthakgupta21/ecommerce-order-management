package com.example.ecommerce.returns.dto;

import com.example.ecommerce.returns.model.ReturnRequest;
import com.example.ecommerce.returns.model.ReturnStatus;

import java.time.Instant;

public record ReturnRequestResponse(
        Long id,
        Long orderItemId,
        int quantity,
        String reason,
        ReturnStatus status,
        Instant requestedAt,
        Instant decidedAt
) {
    public static ReturnRequestResponse from(ReturnRequest returnRequest) {
        return new ReturnRequestResponse(
                returnRequest.getId(), returnRequest.getOrderItemId(), returnRequest.getQuantity(),
                returnRequest.getReason(), returnRequest.getStatus(), returnRequest.getRequestedAt(), returnRequest.getDecidedAt()
        );
    }
}
