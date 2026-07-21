package com.example.ecommerce.returns;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    Optional<Refund> findByReturnRequestId(Long returnRequestId);

    List<Refund> findByStatus(RefundStatus status);
}
