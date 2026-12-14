package com.smartbiz.core.expense.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateExpenseRequest(
        @NotBlank(message = "Expense category is required")
        @Size(min = 2, max = 100, message = "Category must be between 2 and 100 characters")
        String category,

        @NotBlank(message = "Expense title is required")
        @Size(min = 2, max = 200, message = "Title must be between 2 and 200 characters")
        String title,

        @NotNull(message = "Expense amount is required")
        @DecimalMin(value = "0.01", message = "Expense amount must be greater than zero")
        BigDecimal amount,

        @NotNull(message = "Incurred date is required")
        LocalDate incurredOn,

        @Size(max = 1000, message = "Notes must not exceed 1000 characters")
        String notes
) {
}
