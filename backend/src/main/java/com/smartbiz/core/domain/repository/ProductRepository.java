package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID> {
    List<Product> findAllByBusinessIdAndArchivedFalseOrderByNameAsc(UUID businessId);
    Optional<Product> findByIdAndBusinessId(UUID id, UUID businessId);
}
