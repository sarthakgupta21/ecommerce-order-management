package com.example.ecommerce.returns.repo;

import com.example.ecommerce.returns.model.ReturnRequest;
import com.example.ecommerce.returns.model.ReturnStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    List<ReturnRequest> findByStatus(ReturnStatus status);

    List<ReturnRequest> findByOrderItemId(Long orderItemId);
}
