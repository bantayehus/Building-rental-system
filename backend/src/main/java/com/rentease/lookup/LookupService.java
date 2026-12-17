package com.rentease.lookup;

import com.rentease.common.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class LookupService {

    /** Default values every new organization starts with; all are editable. */
    static final Map<LookupCategory, List<String>> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put(LookupCategory.UNIT_TYPE, List.of("Apartment", "Office", "Shop", "Studio", "Warehouse", "Parking"));
        DEFAULTS.put(LookupCategory.EXPENSE_CATEGORY, List.of("Repairs", "Utilities", "Cleaning", "Security", "Salaries", "Taxes", "Insurance", "Other"));
        DEFAULTS.put(LookupCategory.MAINTENANCE_CATEGORY, List.of("Plumbing", "Electrical", "Elevator", "Painting", "Carpentry", "Cleaning", "Other"));
        DEFAULTS.put(LookupCategory.PAYMENT_METHOD, List.of("Cash", "Bank transfer", "Telebirr", "CBE Birr", "Cheque"));
        DEFAULTS.put(LookupCategory.ID_TYPE, List.of("National ID", "Kebele ID", "Passport", "Driving licence", "Business licence"));
        DEFAULTS.put(LookupCategory.EVENT_TYPE, List.of("Wedding", "Meeting", "Conference", "Training", "Birthday", "Graduation", "Other"));
    }

    private final LookupValueRepository repo;

    public LookupService(LookupValueRepository repo) {
        this.repo = repo;
    }

    public record LookupRequest(@NotNull LookupCategory category, @NotBlank @Size(max = 150) String label,
                                @Size(max = 80) String code, Boolean active, Integer sortOrder) {}

    public record LookupResponse(UUID id, LookupCategory category, String code, String label, boolean active, int sortOrder) {
        public static LookupResponse from(LookupValue v) {
            return new LookupResponse(v.getId(), v.getCategory(), v.getCode(), v.getLabel(), v.isActive(), v.getSortOrder());
        }
    }

    /** Seeds the default values of every list that is still empty for the current organization. */
    @Transactional
    public void seedDefaults() {
        DEFAULTS.forEach((category, labels) -> {
            if (!repo.findByCategoryOrderBySortOrderAscLabelAsc(category).isEmpty()) return;
            int i = 0;
            for (String label : labels) {
                LookupValue v = new LookupValue();
                v.setCategory(category);
                v.setLabel(label);
                v.setCode(toCode(label));
                v.setSortOrder(i++);
                repo.save(v);
            }
        });
    }

    @Transactional(readOnly = true)
    public List<LookupValue> list(LookupCategory category) {
        return category == null ? repo.findAllByOrderByCategoryAscSortOrderAscLabelAsc()
                : repo.findByCategoryOrderBySortOrderAscLabelAsc(category);
    }

    @Transactional
    public LookupValue create(LookupRequest r) {
        String code = toCode(r.code() == null || r.code().isBlank() ? r.label() : r.code());
        if (repo.existsByCategoryAndCodeIgnoreCase(r.category(), code)) {
            throw ApiException.conflict("DUPLICATE_LOOKUP", "\"" + r.label() + "\" already exists in this list");
        }
        LookupValue v = new LookupValue();
        v.setCategory(r.category());
        v.setCode(code);
        v.setLabel(r.label().trim());
        v.setActive(r.active() == null || r.active());
        v.setSortOrder(r.sortOrder() == null ? 99 : r.sortOrder());
        return repo.save(v);
    }

    @Transactional
    public LookupValue update(UUID id, LookupRequest r) {
        LookupValue v = repo.findById(id).orElseThrow(() -> ApiException.notFound("Lookup value"));
        v.setLabel(r.label().trim());
        if (r.active() != null) v.setActive(r.active());
        if (r.sortOrder() != null) v.setSortOrder(r.sortOrder());
        return v;
    }

    @Transactional
    public void delete(UUID id) {
        LookupValue v = repo.findById(id).orElseThrow(() -> ApiException.notFound("Lookup value"));
        repo.delete(v);
    }

    static String toCode(String label) {
        return label.trim().toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
    }
}
