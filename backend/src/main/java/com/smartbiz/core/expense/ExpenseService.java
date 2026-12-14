package com.smartbiz.core.expense;

import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.ExpenseStatus;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.ExpenseRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import com.smartbiz.core.expense.dto.CreateExpenseRequest;
import com.smartbiz.core.expense.dto.ExpenseResponse;
import com.smartbiz.core.expense.dto.UpdateExpenseRequest;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final UserRepository userRepository;

    public ExpenseService(ExpenseRepository expenseRepository, UserRepository userRepository) {
        this.expenseRepository = expenseRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> listExpenses(
            UUID businessId,
            String search,
            String category,
            ExpenseStatus status,
            String from,
            String to,
            int page,
            int size
    ) {
        LocalDate fromDate = parseLocalDate(from);
        LocalDate toDate = parseLocalDate(to);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException("'from' date cannot be after 'to' date.");
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "incurredOn", "createdAt")
        );

        Specification<Expense> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(
                        cb.lower(root.get("category")),
                        category.trim().toLowerCase(Locale.ROOT)
                ));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("incurredOn"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("incurredOn"), toDate));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("category")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("notes"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Expense> result = expenseRepository.findAll(spec, pageable);
        Map<UUID, String> userNames = resolveUserNames(result.getContent());
        Page<ExpenseResponse> mapped = result.map(e ->
                toResponse(e, userNames.getOrDefault(e.getRecordedByUserId(), "User"))
        );
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public ExpenseResponse getExpense(UUID businessId, UUID expenseId) {
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found."));
        return toResponse(expense, resolveUserName(expense.getRecordedByUserId()));
    }

    @Transactional
    public ExpenseResponse createExpense(UUID businessId, UUID actorUserId, CreateExpenseRequest request) {
        Expense expense = new Expense();
        expense.setBusinessId(businessId);
        expense.setRecordedByUserId(actorUserId);
        expense.setCategory(request.category().trim());
        expense.setTitle(request.title().trim());
        expense.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        expense.setIncurredOn(request.incurredOn());
        expense.setNotes(trimToNull(request.notes()));
        expense.setStatus(ExpenseStatus.ACTIVE);

        expense = expenseRepository.save(expense);
        return toResponse(expense, resolveUserName(actorUserId));
    }

    @Transactional
    public ExpenseResponse updateExpense(UUID businessId, UUID expenseId, UpdateExpenseRequest request) {
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found."));

        if (expense.getStatus() == ExpenseStatus.CANCELLED) {
            throw new ConflictException("Cancelled expense records are immutable and cannot be edited.");
        }

        expense.setCategory(request.category().trim());
        expense.setTitle(request.title().trim());
        expense.setAmount(request.amount().setScale(2, RoundingMode.HALF_UP));
        expense.setIncurredOn(request.incurredOn());
        expense.setNotes(trimToNull(request.notes()));

        expense = expenseRepository.save(expense);
        return toResponse(expense, resolveUserName(expense.getRecordedByUserId()));
    }

    @Transactional
    public ExpenseResponse cancelExpense(
            UUID businessId,
            UUID actorUserId,
            UUID expenseId,
            String reason
    ) {
        Expense expense = expenseRepository.findByIdAndBusinessId(expenseId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found."));

        if (expense.getStatus() == ExpenseStatus.CANCELLED) {
            throw new ConflictException("Expense record is already cancelled.");
        }

        String resolvedReason = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Expense deactivated";

        expense.setStatus(ExpenseStatus.CANCELLED);
        expense.setCancelledAt(Instant.now());
        expense.setCancelledByUserId(actorUserId);
        expense.setCancellationReason(resolvedReason);

        expense = expenseRepository.save(expense);
        return toResponse(expense, resolveUserName(expense.getRecordedByUserId()));
    }

    private ExpenseResponse toResponse(Expense expense, String recordedByName) {
        return new ExpenseResponse(
                expense.getId(),
                expense.getCategory(),
                expense.getTitle(),
                expense.getAmount(),
                expense.getIncurredOn(),
                expense.getNotes(),
                expense.getStatus(),
                expense.getRecordedByUserId(),
                recordedByName,
                expense.getCancelledAt(),
                expense.getCancelledByUserId(),
                expense.getCancellationReason(),
                expense.getCreatedAt(),
                expense.getUpdatedAt()
        );
    }

    private Map<UUID, String> resolveUserNames(List<Expense> expenses) {
        List<UUID> ids = expenses.stream().map(Expense::getRecordedByUserId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private String resolveUserName(UUID userId) {
        return userRepository.findById(userId).map(User::getFullName).orElse("User");
    }

    private LocalDate parseLocalDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid date format (expected YYYY-MM-DD): " + raw);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
