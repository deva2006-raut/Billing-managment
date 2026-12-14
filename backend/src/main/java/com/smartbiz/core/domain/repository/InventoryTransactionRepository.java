package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.InventoryTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface InventoryTransactionRepository
        extends JpaRepository<InventoryTransaction, UUID>, JpaSpecificationExecutor<InventoryTransaction> {
    List<InventoryTransaction> findAllByBusinessIdAndProductIdOrderByCreatedAtDesc(UUID businessId, UUID productId);
    List<InventoryTransaction> findAllByBusinessIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            UUID businessId, Instant from, Instant to);
}
