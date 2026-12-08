package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    List<Category> findAllByBusinessIdOrderByNameAsc(UUID businessId);
    Optional<Category> findByIdAndBusinessId(UUID id, UUID businessId);
}
