package com.smartbiz.core.domain.repository;

import com.smartbiz.core.domain.model.BusinessMembership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BusinessMembershipRepository extends JpaRepository<BusinessMembership, UUID> {

    @EntityGraph(attributePaths = {"business", "user"})
    List<BusinessMembership> findAllByUserIdAndActiveTrueOrderByCreatedAtAsc(UUID userId);

    @EntityGraph(attributePaths = {"business", "user"})
    Optional<BusinessMembership> findByUserIdAndBusinessIdAndActiveTrue(UUID userId, UUID businessId);

    @EntityGraph(attributePaths = {"user", "business"})
    List<BusinessMembership> findAllByBusinessIdAndActiveTrueOrderByCreatedAtAsc(UUID businessId);

    Optional<BusinessMembership> findByIdAndBusinessId(UUID id, UUID businessId);

    Optional<BusinessMembership> findByUserIdAndBusinessId(UUID userId, UUID businessId);

    boolean existsByUserIdAndBusinessIdAndActiveTrue(UUID userId, UUID businessId);
}
