package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, UUID> {

    List<InvoiceItem> findAllByInvoiceId(UUID invoiceId);

    @Query("""
            SELECT ii FROM InvoiceItem ii
            JOIN FETCH ii.invoice i
            WHERE i.businessId = :businessId
              AND i.status IN :statuses
              AND i.issuedAt >= :from
              AND i.issuedAt <= :to
            """)
    List<InvoiceItem> findAnalyticsItemsByBusinessAndPeriod(
            @Param("businessId") UUID businessId,
            @Param("statuses") Collection<InvoiceStatus> statuses,
            @Param("from") Instant from,
            @Param("to") Instant to
    );
}
