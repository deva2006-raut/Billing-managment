package com.smartbiz.core.billing;

import com.smartbiz.core.billing.dto.PaymentResponse;
import com.smartbiz.core.billing.dto.RecordPaymentRequest;
import com.smartbiz.core.common.BadRequestException;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.DateFilterUtils;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentMethod;
import com.smartbiz.core.domain.model.PaymentStatus;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.PaymentRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final UserRepository userRepository;

    public PaymentService(
            PaymentRepository paymentRepository,
            InvoiceRepository invoiceRepository,
            UserRepository userRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listPayments(
            UUID businessId,
            UUID invoiceId,
            PaymentMethod method,
            String from,
            String to,
            int page,
            int size
    ) {
        return listPayments(businessId, invoiceId, method, null, true, from, to, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listPayments(
            UUID businessId,
            UUID invoiceId,
            PaymentMethod method,
            InvoiceStatus invoiceStatus,
            boolean includeCancelledInvoices,
            String from,
            String to,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "paidAt")
        );

        Instant fromInstant = DateFilterUtils.parseDateBound(from, true);
        Instant toInstant = DateFilterUtils.parseDateBound(to, false);

        Specification<Payment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (invoiceId != null) {
                predicates.add(cb.equal(root.get("invoiceId"), invoiceId));
            }
            if (method != null) {
                predicates.add(cb.equal(root.get("paymentMethod"), method));
            }
            if (fromInstant != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("paidAt"), fromInstant));
            }
            if (toInstant != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("paidAt"), toInstant));
            }
            if (invoiceStatus != null) {
                Subquery<UUID> invSub = query.subquery(UUID.class);
                Root<Invoice> invRoot = invSub.from(Invoice.class);
                invSub.select(invRoot.get("id")).where(
                        cb.equal(invRoot.get("businessId"), businessId),
                        cb.equal(invRoot.get("status"), invoiceStatus)
                );
                predicates.add(root.get("invoiceId").in(invSub));
            } else if (!includeCancelledInvoices) {
                Subquery<UUID> invSub = query.subquery(UUID.class);
                Root<Invoice> invRoot = invSub.from(Invoice.class);
                invSub.select(invRoot.get("id")).where(
                        cb.equal(invRoot.get("businessId"), businessId),
                        invRoot.get("status").in(
                                InvoiceStatus.ISSUED,
                                InvoiceStatus.PARTIALLY_PAID,
                                InvoiceStatus.PAID
                        )
                );
                predicates.add(root.get("invoiceId").in(invSub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Payment> pageResult = paymentRepository.findAll(spec, pageable);
        List<Payment> content = pageResult.getContent();

        Map<UUID, Invoice> invoicesById = loadInvoices(content);
        Map<UUID, String> userNames = loadUserNames(content);

        Page<PaymentResponse> mapped = pageResult.map(p -> PaymentResponse.from(
                p,
                invoicesById.get(p.getInvoiceId()),
                userNames.getOrDefault(p.getRecordedByUserId(), "User")
        ));
        return PageResponse.from(mapped);
    }

    @Transactional
    public PaymentResponse recordPayment(
            UUID businessId,
            UUID actorUserId,
            UUID invoiceId,
            RecordPaymentRequest request
    ) {
        Invoice invoice = invoiceRepository.findByIdAndBusinessIdForUpdate(invoiceId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found."));

        if (invoice.getStatus() == InvoiceStatus.DRAFT) {
            throw new ConflictException("Cannot record payment on a draft invoice. Issue the invoice first.");
        }
        if (invoice.getStatus() == InvoiceStatus.CANCELLED || invoice.getStatus() == InvoiceStatus.VOID) {
            throw new ConflictException("Cannot record payment on a cancelled invoice.");
        }
        if (invoice.getStatus() == InvoiceStatus.PAID
                || invoice.getBalanceDue().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ConflictException("Invoice is already fully paid.");
        }

        BigDecimal paymentAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        if (paymentAmount.compareTo(invoice.getBalanceDue()) > 0) {
            throw new BadRequestException(
                    "Payment amount (" + paymentAmount + ") exceeds outstanding balance due ("
                            + invoice.getBalanceDue() + ")."
            );
        }

        Payment payment = new Payment();
        payment.setBusinessId(businessId);
        payment.setInvoiceId(invoice.getId());
        payment.setRecordedByUserId(actorUserId);
        payment.setAmount(paymentAmount);
        payment.setPaymentMethod(request.paymentMethod());
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setReferenceCode(trimToNull(request.referenceCode()));
        payment.setNotes(trimToNull(request.notes()));
        payment.setPaidAt(Instant.now());
        payment = paymentRepository.save(payment);

        BigDecimal nextPaid = invoice.getPaidAmount().add(paymentAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal nextBalance = invoice.getTotalAmount().subtract(nextPaid).setScale(2, RoundingMode.HALF_UP);
        invoice.setPaidAmount(nextPaid);
        invoice.setBalanceDue(nextBalance);
        invoice.setStatus(nextBalance.compareTo(BigDecimal.ZERO) == 0
                ? InvoiceStatus.PAID
                : InvoiceStatus.PARTIALLY_PAID);
        invoiceRepository.save(invoice);

        String actorName = userRepository.findById(actorUserId)
                .map(User::getFullName)
                .orElse("User");

        return PaymentResponse.from(payment, invoice, actorName);
    }

    private Map<UUID, Invoice> loadInvoices(List<Payment> payments) {
        List<UUID> ids = payments.stream().map(Payment::getInvoiceId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return invoiceRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Invoice::getId, inv -> inv));
    }

    private Map<UUID, String> loadUserNames(List<Payment> payments) {
        List<UUID> ids = payments.stream().map(Payment::getRecordedByUserId).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
