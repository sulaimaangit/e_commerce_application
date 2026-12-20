package com.example.catalog_service.service;

import com.example.catalog_service.dto.BrandRequest;
import com.example.catalog_service.dto.BrandResponse;
import com.example.catalog_service.entity.Brand;
import com.example.catalog_service.exception.ApiException;
import com.example.catalog_service.repository.BrandRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BrandService {
    private final BrandRepository brands;

    @Transactional(readOnly = true)
    public List<BrandResponse> list(boolean includeInactive) {
        return (includeInactive ? brands.findAllByOrderByNameAsc() : brands.findAllByActiveTrueOrderByNameAsc())
                .stream().map(BrandResponse::from).toList();
    }

    @Transactional
    public BrandResponse create(BrandRequest request) {
        String name = request.name().trim();
        requireFreeName(name, null);
        Brand brand = new Brand();
        brand.setName(name);
        brand.setSlug(Slugs.unique(name, brands::existsBySlug));
        brand.setActive(request.active() == null || request.active());
        return BrandResponse.from(brands.save(brand));
    }

    @Transactional
    public BrandResponse update(Long id, BrandRequest request) {
        Brand brand = find(id);
        String name = request.name().trim();
        requireFreeName(name, id);
        brand.setName(name);
        if (request.active() != null) brand.setActive(request.active());
        return BrandResponse.from(brands.save(brand));
    }

    /** Brands stay referenced by their products, so they are only ever switched off, never deleted. */
    @Transactional
    public BrandResponse deactivate(Long id) {
        Brand brand = find(id);
        brand.setActive(false);
        return BrandResponse.from(brands.save(brand));
    }

    private Brand find(Long id) {
        return brands.findById(id).orElseThrow(() -> ApiException.notFound("Brand not found"));
    }

    private void requireFreeName(String name, Long selfId) {
        brands.findByNameIgnoreCase(name).filter(other -> !other.getId().equals(selfId)).ifPresent(other -> {
            throw ApiException.conflict("Brand already exists", "name", "A brand with this name already exists");
        });
    }
}
