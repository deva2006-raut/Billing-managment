package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    List<Invoice> findAllByBusinessIdOrderByIssuedAtDesc(UUID businessId);
    Optional<Invoice> findByIdAndBusinessId(UUID id, UUID businessId);
}
