package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.ExpenseStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository
        extends JpaRepository<Expense, UUID>, JpaSpecificationExecutor<Expense> {
    List<Expense> findAllByBusinessIdOrderByIncurredOnDesc(UUID businessId);
    List<Expense> findAllByBusinessIdAndStatusAndIncurredOnBetweenOrderByIncurredOnDesc(
            UUID businessId, ExpenseStatus status, LocalDate from, LocalDate to);
    Optional<Expense> findByIdAndBusinessId(UUID id, UUID businessId);
}
