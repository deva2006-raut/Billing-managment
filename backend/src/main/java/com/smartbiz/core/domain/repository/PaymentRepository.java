package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findAllByBusinessIdOrderByPaidAtDesc(UUID businessId);
    Optional<Payment> findByIdAndBusinessId(UUID id, UUID businessId);
}
