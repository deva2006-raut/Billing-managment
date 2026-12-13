package com.smartbiz.core.inventory.dto;

import com.smartbiz.core.domain.model.InventoryTransactionType;

import java.time.Instant;
import java.util.UUID;

public record InventoryTransactionResponse(
        UUID id,
        UUID productId,
        String productName,
        String productSku,
        InventoryTransactionType transactionType,
        int quantity,
        int quantityDelta,
        int previousQuantity,
        int newQuantity,
        String reason,
        String referenceType,
        UUID referenceId,
        UUID createdBy,
        String createdByName,
        Instant createdAt
) {
}
