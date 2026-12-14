package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository
        extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {

    List<Invoice> findAllByBusinessIdOrderByIssuedAtDesc(UUID businessId);

    List<Invoice> findAllByBusinessIdAndCustomerIdOrderByIssuedAtDesc(UUID businessId, UUID customerId);

    List<Invoice> findAllByBusinessIdAndIssuedAtBetweenOrderByIssuedAtDesc(
            UUID businessId, Instant from, Instant to);

    List<Invoice> findAllByBusinessIdAndStatusInAndIssuedAtBetweenOrderByIssuedAtDesc(
            UUID businessId, Collection<InvoiceStatus> statuses, Instant from, Instant to);

    List<Invoice> findAllByBusinessIdAndStatusIn(UUID businessId, Collection<InvoiceStatus> statuses);

    Optional<Invoice> findByIdAndBusinessId(UUID id, UUID businessId);

    Optional<Invoice> findByBusinessIdAndIdempotencyKey(UUID businessId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.id = :id AND i.businessId = :businessId")
    Optional<Invoice> findByIdAndBusinessIdForUpdate(@Param("id") UUID id, @Param("businessId") UUID businessId);
}
