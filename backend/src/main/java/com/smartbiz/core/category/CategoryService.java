package com.smartbiz.core.category;

import com.smartbiz.core.category.dto.CategoryResponse;
import com.smartbiz.core.category.dto.CreateCategoryRequest;
import com.smartbiz.core.category.dto.UpdateCategoryRequest;
import com.smartbiz.core.common.ConflictException;
import com.smartbiz.core.common.PageResponse;
import com.smartbiz.core.common.ResourceNotFoundException;
import com.smartbiz.core.domain.model.Category;
import com.smartbiz.core.domain.repository.BusinessRepository;
import com.smartbiz.core.domain.repository.CategoryRepository;
import com.smartbiz.core.domain.repository.ProductRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final BusinessRepository businessRepository;

    public CategoryService(
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            BusinessRepository businessRepository
    ) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.businessRepository = businessRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<CategoryResponse> listCategories(
            UUID businessId,
            String search,
            Boolean active,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        PageRequest pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "name"));

        Specification<Category> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("businessId"), businessId));

            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<CategoryResponse> mapped = categoryRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public CategoryResponse getCategory(UUID businessId, UUID categoryId) {
        Category category = categoryRepository.findByIdAndBusinessId(categoryId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));
        return toResponse(category);
    }

    @Transactional
    public CategoryResponse createCategory(UUID businessId, CreateCategoryRequest request) {
        lockBusinessForIdentifierGeneration(businessId);
        String normalizedName = request.name().trim();
        if (categoryRepository.existsByBusinessIdAndNameIgnoreCase(businessId, normalizedName)) {
            throw new ConflictException("A category with this name already exists.");
        }

        Category category = new Category();
        category.setBusinessId(businessId);
        category.setName(normalizedName);
        category.setDescription(trimToNull(request.description()));
        category.setActive(true);
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse updateCategory(UUID businessId, UUID categoryId, UpdateCategoryRequest request) {
        lockBusinessForIdentifierGeneration(businessId);
        Category category = categoryRepository.findByIdAndBusinessId(categoryId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        String normalizedName = request.name().trim();
        if (categoryRepository.existsByBusinessIdAndNameIgnoreCaseAndIdNot(businessId, normalizedName, categoryId)) {
            throw new ConflictException("A category with this name already exists.");
        }

        if (request.active() != null && !request.active() && category.isActive()) {
            ensureNoActiveProducts(businessId, categoryId);
        }

        category.setName(normalizedName);
        category.setDescription(trimToNull(request.description()));
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse deactivateCategory(UUID businessId, UUID categoryId) {
        Category category = categoryRepository.findByIdAndBusinessId(categoryId, businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        if (category.isActive()) {
            ensureNoActiveProducts(businessId, categoryId);
            category.setActive(false);
            category = categoryRepository.save(category);
        }
        return toResponse(category);
    }

    private void lockBusinessForIdentifierGeneration(UUID businessId) {
        businessRepository.findByIdForUpdate(businessId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found."));
    }

    private void ensureNoActiveProducts(UUID businessId, UUID categoryId) {
        if (productRepository.existsByBusinessIdAndCategoryIdAndActiveTrue(businessId, categoryId)) {
            throw new ConflictException("Cannot deactivate category while active products are assigned to it.");
        }
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getDescription(),
                category.isActive(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
