package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID>, JpaSpecificationExecutor<Category> {
    List<Category> findAllByBusinessIdOrderByNameAsc(UUID businessId);
    Optional<Category> findByIdAndBusinessId(UUID id, UUID businessId);
    Optional<Category> findByIdAndBusinessIdAndActiveTrue(UUID id, UUID businessId);
    boolean existsByBusinessIdAndNameIgnoreCase(UUID businessId, String name);
    boolean existsByBusinessIdAndNameIgnoreCaseAndIdNot(UUID businessId, String name, UUID id);
}
