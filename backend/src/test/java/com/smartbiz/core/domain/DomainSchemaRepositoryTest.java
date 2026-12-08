package com.smartbiz.core.domain;

import com.smartbiz.core.domain.model.Business;
import com.smartbiz.core.domain.model.BusinessMembership;
import com.smartbiz.core.domain.model.Category;
import com.smartbiz.core.domain.model.Customer;
import com.smartbiz.core.domain.model.Expense;
import com.smartbiz.core.domain.model.InventoryTransaction;
import com.smartbiz.core.domain.model.InventoryTransactionType;
import com.smartbiz.core.domain.model.Invoice;
import com.smartbiz.core.domain.model.InvoiceItem;
import com.smartbiz.core.domain.model.InvoiceStatus;
import com.smartbiz.core.domain.model.Payment;
import com.smartbiz.core.domain.model.PaymentMethod;
import com.smartbiz.core.domain.model.PaymentStatus;
import com.smartbiz.core.domain.model.Product;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.model.User;
import com.smartbiz.core.domain.repository.BusinessMembershipRepository;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.CustomerRepository;
import com.smartbiz.core.domain.repository.ExpenseRepository;
import com.smartbiz.core.domain.repository.InventoryTransactionRepository;
import com.smartbiz.core.domain.repository.InvoiceItemRepository;
import com.smartbiz.core.domain.repository.InvoiceRepository;
import com.smartbiz.core.domain.repository.PaymentRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import com.smartbiz.core.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DomainSchemaRepositoryTest {

    @Autowired private UserRepository userRepository;
    @Autowired private BusinessRepository businessRepository;
    @Autowired private BusinessMembershipRepository membershipRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private InvoiceItemRepository invoiceItemRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private InventoryTransactionRepository inventoryTransactionRepository;
    @Autowired private ExpenseRepository expenseRepository;

    @Test
    void persistsAndQueriesAllCoreEntitiesWithBigDecimalAndTenantIsolation() {
        User owner = new User();
        owner.setFullName("Schema Owner");
        owner.setEmail("schema.owner+" + UUID.randomUUID() + "@example.com");
        owner.setPasswordHash("$2a$12$abcdefghijklmnopqrstuu5n9N5n9N5n9N5n9N5n9N5n9N5n9N5n9");
        owner = userRepository.save(owner);

        Business bizA = new Business();
        bizA.setName("Alpha Biz");
        bizA.setCurrencyCode("USD");
        bizA.setTaxRatePercent(new BigDecimal("8.25"));
        bizA = businessRepository.save(bizA);

        Business bizB = new Business();
        bizB.setName("Beta Biz");
        bizB = businessRepository.save(bizB);

        BusinessMembership membership = new BusinessMembership();
        membership.setUser(owner);
        membership.setBusiness(bizA);
        membership.setRole(Role.OWNER);
        membershipRepository.save(membership);

        Category category = new Category();
        category.setBusinessId(bizA.getId());
        category.setName("Electronics");
        category = categoryRepository.save(category);

        Customer customer = new Customer();
        customer.setBusinessId(bizA.getId());
        customer.setName("Acme Corp");
        customer = customerRepository.save(customer);

        Product product = new Product();
        product.setBusinessId(bizA.getId());
        product.setCategoryId(category.getId());
        product.setSku("SKU-001");
        product.setName("Thermal Printer");
        product.setUnitPrice(new BigDecimal("149.99"));
        product.setCostPrice(new BigDecimal("95.50"));
        product.setStockQuantity(20);
        product = productRepository.save(product);

        InventoryTransaction invTx = new InventoryTransaction();
        invTx.setBusinessId(bizA.getId());
        invTx.setProductId(product.getId());
        invTx.setPerformedByUserId(owner.getId());
        invTx.setTransactionType(InventoryTransactionType.INITIAL);
        invTx.setQuantityDelta(20);
        invTx.setBalanceAfter(20);
        inventoryTransactionRepository.save(invTx);

        Invoice invoice = new Invoice();
        invoice.setBusinessId(bizA.getId());
        invoice.setCustomerId(customer.getId());
        invoice.setCreatedByUserId(owner.getId());
        invoice.setInvoiceNumber("INV-2026-0001");
        invoice.setSubtotal(new BigDecimal("299.98"));
        invoice.setTaxAmount(new BigDecimal("24.75"));
        invoice.setDiscountAmount(BigDecimal.ZERO);
        invoice.setTotalAmount(new BigDecimal("324.73"));
        invoice.setStatus(InvoiceStatus.PAID);
        invoice = invoiceRepository.save(invoice);

        InvoiceItem item = new InvoiceItem();
        item.setInvoice(invoice);
        item.setProductId(product.getId());
        item.setProductNameSnapshot(product.getName());
        item.setUnitPriceSnapshot(new BigDecimal("149.99"));
        item.setQuantity(2);
        item.setLineTotal(new BigDecimal("299.98"));
        invoiceItemRepository.save(item);

        Payment payment = new Payment();
        payment.setBusinessId(bizA.getId());
        payment.setInvoiceId(invoice.getId());
        payment.setRecordedByUserId(owner.getId());
        payment.setAmount(new BigDecimal("324.73"));
        payment.setPaymentMethod(PaymentMethod.CARD);
        payment.setStatus(PaymentStatus.COMPLETED);
        paymentRepository.save(payment);

        Expense expense = new Expense();
        expense.setBusinessId(bizA.getId());
        expense.setRecordedByUserId(owner.getId());
        expense.setCategory("Utilities");
        expense.setTitle("Internet Bill");
        expense.setAmount(new BigDecimal("79.50"));
        expense.setIncurredOn(LocalDate.of(2026, 12, 6));
        expenseRepository.save(expense);

        // Verify strict businessId-scoped queries return bizA records and never leak to bizB
        assertThat(productRepository.findByIdAndBusinessId(product.getId(), bizA.getId())).isPresent();
        assertThat(productRepository.findByIdAndBusinessId(product.getId(), bizB.getId())).isEmpty();
        assertThat(invoiceRepository.findByIdAndBusinessId(invoice.getId(), bizB.getId())).isEmpty();
        assertThat(customerRepository.findByIdAndBusinessId(customer.getId(), bizB.getId())).isEmpty();
        assertThat(expenseRepository.findByIdAndBusinessId(expense.getId(), bizB.getId())).isEmpty();
        assertThat(invoiceItemRepository.findAllByInvoiceId(invoice.getId())).hasSize(1);
        assertThat(paymentRepository.findAllByBusinessIdOrderByPaidAtDesc(bizA.getId())).hasSize(1);
    }
}
