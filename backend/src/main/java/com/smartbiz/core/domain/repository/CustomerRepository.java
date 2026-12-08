package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    List<Customer> findAllByBusinessIdOrderByNameAsc(UUID businessId);
    Optional<Customer> findByIdAndBusinessId(UUID id, UUID businessId);
}
