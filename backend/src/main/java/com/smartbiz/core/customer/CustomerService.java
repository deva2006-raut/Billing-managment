package com.smartbiz.core.customer;

import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.customer.dto.CreateCustomerRequest;
import com.smartbiz.core.customer.dto.CustomerResponse;
import com.smartbiz.core.customer.dto.UpdateCustomerRequest;
import com.smartbiz.core.domain.model.Customer;
import com.smartbiz.core.domain.model.Role;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CustomerRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BusinessRepository businessRepository;

    public CustomerService(CustomerRepository customerRepository, BusinessRepository businessRepository) {
        this.customerRepository = customerRepository;
        this.businessRepository = businessRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> listCustomers(
            UUID businessId,
            String search,
            Boolean active,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.ASC, "name")
        );

        Specification<Customer> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("customerCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("gstin"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<CustomerResponse> mapped = customerRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(UUID businessId, UUID customerId) {
        Customer customer = customerRepository.findByIdAndBusinessId(customerId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse createCustomer(UUID businessId, CreateCustomerRequest request) {
        lockBusinessForIdentifierGeneration(businessId);
        String email = normalizeLower(request.email());
        String phone = trimToNull(request.phone());
        String gstin = normalizeUpper(request.gstin());
        String stateCode = normalizeUpper(request.stateCode());
        String customerCode = normalizeUpper(request.customerCode());

        if (customerCode == null) {
            customerCode = generateCustomerCode(businessId);
        } else if (customerRepository.existsByBusinessIdAndCustomerCodeIgnoreCase(businessId, customerCode)) {
            throw new ConflictException("A customer with this code already exists in your business.");
        }

        validateUniqueness(businessId, null, email, phone);

        Customer customer = new Customer();
        customer.setBusinessId(businessId);
        customer.setCustomerCode(customerCode);
        customer.setName(request.name().trim());
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setAddress(trimToNull(request.address()));
        customer.setGstin(gstin);
        customer.setStateCode(stateCode);
        customer.setActive(true);

        customer = customerRepository.save(customer);
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse updateCustomer(UUID businessId, UUID customerId, UpdateCustomerRequest request) {
        return updateCustomer(businessId, customerId, Role.OWNER, request);
    }

    @Transactional
    public CustomerResponse updateCustomer(
            UUID businessId,
            UUID customerId,
            Role actorRole,
            UpdateCustomerRequest request
    ) {
        lockBusinessForIdentifierGeneration(businessId);
        Customer customer = customerRepository.findByIdAndBusinessId(customerId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));

        if (request.active() != null
                && !request.active().equals(customer.isActive())
                && actorRole == Role.STAFF) {
            throw new AccessDeniedException("Only OWNER or ADMIN can activate or deactivate customers.");
        }

        String email = normalizeLower(request.email());
        String phone = trimToNull(request.phone());
        String gstin = normalizeUpper(request.gstin());
        String stateCode = normalizeUpper(request.stateCode());
        String customerCode = normalizeUpper(request.customerCode());

        if (customerCode != null
                && customerRepository.existsByBusinessIdAndCustomerCodeIgnoreCaseAndIdNot(
                        businessId, customerCode, customerId)) {
            throw new ConflictException("A customer with this code already exists in your business.");
        }

        validateUniqueness(businessId, customerId, email, phone);

        if (customerCode != null) {
            customer.setCustomerCode(customerCode);
        }
        customer.setName(request.name().trim());
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setAddress(trimToNull(request.address()));
        customer.setGstin(gstin);
        customer.setStateCode(stateCode);
        if (request.active() != null) {
            customer.setActive(request.active());
        }

        customer = customerRepository.save(customer);
        return toResponse(customer);
    }

    @Transactional
    public CustomerResponse deactivateCustomer(UUID businessId, UUID customerId) {
        Customer customer = customerRepository.findByIdAndBusinessId(customerId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found."));

        if (customer.isActive()) {
            customer.setActive(false);
            customer = customerRepository.save(customer);
        }
        return toResponse(customer);
    }

    private void validateUniqueness(UUID businessId, UUID excludeId, String email, String phone) {
        if (email != null) {
            boolean emailExists = excludeId == null
                    ? customerRepository.existsByBusinessIdAndEmailIgnoreCase(businessId, email)
                    : customerRepository.existsByBusinessIdAndEmailIgnoreCaseAndIdNot(businessId, email, excludeId);
            if (emailExists) {
                throw new ConflictException("A customer with this email already exists in your business.");
            }
        }
        if (phone != null) {
            boolean phoneExists = excludeId == null
                    ? customerRepository.existsByBusinessIdAndPhone(businessId, phone)
                    : customerRepository.existsByBusinessIdAndPhoneAndIdNot(businessId, phone, excludeId);
            if (phoneExists) {
                throw new ConflictException("A customer with this phone number already exists in your business.");
            }
        }
    }

    private void lockBusinessForIdentifierGeneration(UUID businessId) {
        businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
    }

    private String generateCustomerCode(UUID businessId) {
        long seq = customerRepository.countByBusinessId(businessId) + 1;
        String candidate = String.format("CUST-%04d", seq);
        while (customerRepository.existsByBusinessIdAndCustomerCodeIgnoreCase(businessId, candidate)) {
            seq++;
            candidate = String.format("CUST-%04d", seq);
        }
        return candidate;
    }

    private CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getCustomerCode(),
                customer.getName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getGstin(),
                customer.getStateCode(),
                customer.isActive(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeLower(String value) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed.toLowerCase(Locale.ROOT) : null;
    }

    private String normalizeUpper(String value) {
        String trimmed = trimToNull(value);
        return trimmed != null ? trimmed.toUpperCase(Locale.ROOT) : null;
    }
}
