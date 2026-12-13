package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository
        extends JpaRepository<Customer, UUID>, JpaSpecificationExecutor<Customer> {

    List<Customer> findAllByBusinessIdOrderByNameAsc(UUID businessId);

    Optional<Customer> findByIdAndBusinessId(UUID id, UUID businessId);

    boolean existsByBusinessIdAndCustomerCodeIgnoreCase(UUID businessId, String customerCode);

    boolean existsByBusinessIdAndCustomerCodeIgnoreCaseAndIdNot(UUID businessId, String customerCode, UUID id);

    boolean existsByBusinessIdAndEmailIgnoreCase(UUID businessId, String email);

    boolean existsByBusinessIdAndEmailIgnoreCaseAndIdNot(UUID businessId, String email, UUID id);

    boolean existsByBusinessIdAndPhone(UUID businessId, String phone);

    boolean existsByBusinessIdAndPhoneAndIdNot(UUID businessId, String phone, UUID id);

    long countByBusinessId(UUID businessId);
}
