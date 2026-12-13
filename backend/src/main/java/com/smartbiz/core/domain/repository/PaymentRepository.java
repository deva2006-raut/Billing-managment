package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository
        extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    List<Payment> findAllByBusinessIdOrderByPaidAtDesc(UUID businessId);

    List<Payment> findAllByInvoiceIdAndBusinessIdOrderByPaidAtDesc(UUID invoiceId, UUID businessId);

    Optional<Payment> findByIdAndBusinessId(UUID id, UUID businessId);
}
