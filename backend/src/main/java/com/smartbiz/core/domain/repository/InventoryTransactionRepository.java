package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.InventoryTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, UUID> {
    List<InventoryTransaction> findAllByBusinessIdAndProductIdOrderByCreatedAtDesc(UUID businessId, UUID productId);
}
