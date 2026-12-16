package com.rentease.lookup;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LookupValueRepository extends JpaRepository<LookupValue, UUID> {
    List<LookupValue> findAllByOrderByCategoryAscSortOrderAscLabelAsc();
    List<LookupValue> findByCategoryOrderBySortOrderAscLabelAsc(LookupCategory category);
    boolean existsByCategoryAndCodeIgnoreCase(LookupCategory category, String code);
    long count();
}
