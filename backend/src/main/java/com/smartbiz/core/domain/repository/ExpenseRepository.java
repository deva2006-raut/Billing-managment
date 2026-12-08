package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Expense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    List<Expense> findAllByBusinessIdOrderByIncurredOnDesc(UUID businessId);
    Optional<Expense> findByIdAndBusinessId(UUID id, UUID businessId);
}
