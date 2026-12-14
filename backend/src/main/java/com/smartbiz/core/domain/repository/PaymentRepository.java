package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository
        extends JpaRepository<Payment, UUID>, JpaSpecificationExecutor<Payment> {

    List<Payment> findAllByBusinessIdOrderByPaidAtDesc(UUID businessId);

    List<Payment> findAllByInvoiceIdAndBusinessIdOrderByPaidAtDesc(UUID invoiceId, UUID businessId);

    @Query("""
            SELECT p FROM Payment p
            JOIN Invoice i ON i.id = p.invoiceId
            WHERE p.businessId = :businessId
              AND i.businessId = :businessId
              AND p.status = :paymentStatus
              AND i.status NOT IN ('CANCELLED', 'VOID', 'DRAFT')
              AND p.paidAt >= :from
              AND p.paidAt <= :to
            """)
    List<Payment> findActivePaymentsByBusinessAndPeriod(
            @Param("businessId") UUID businessId,
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    Optional<Payment> findByIdAndBusinessId(UUID id, UUID businessId);
}
