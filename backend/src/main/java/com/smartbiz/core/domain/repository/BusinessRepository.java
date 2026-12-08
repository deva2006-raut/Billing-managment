package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.Business;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BusinessRepository extends JpaRepository<Business, UUID> {
}
