package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {
    List<Product> findAllByBusinessIdOrderByNameAsc(UUID businessId);
    List<Product> findAllByBusinessIdAndArchivedFalseOrderByNameAsc(UUID businessId);
    List<Product> findAllByBusinessIdAndActiveTrueOrderByNameAsc(UUID businessId);
    Optional<Product> findByIdAndBusinessId(UUID id, UUID businessId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id AND p.businessId = :businessId")
    Optional<Product> findByIdAndBusinessIdForUpdate(@Param("id") UUID id, @Param("businessId") UUID businessId);

    boolean existsByBusinessIdAndSkuIgnoreCase(UUID businessId, String sku);
    boolean existsByBusinessIdAndSkuIgnoreCaseAndIdNot(UUID businessId, String sku, UUID id);
    boolean existsByBusinessIdAndBarcodeIgnoreCase(UUID businessId, String barcode);
    boolean existsByBusinessIdAndBarcodeIgnoreCaseAndIdNot(UUID businessId, String barcode, UUID id);
    boolean existsByBusinessIdAndCategoryIdAndActiveTrue(UUID businessId, UUID categoryId);
}
