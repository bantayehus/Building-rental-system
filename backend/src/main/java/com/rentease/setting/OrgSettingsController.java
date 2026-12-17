package com.rentease.setting;

import com.rentease.setting.OrgSettingsService.SettingsRequest;
import com.rentease.setting.OrgSettingsService.SettingsResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/settings")
public class OrgSettingsController {

    private final OrgSettingsService service;

    public OrgSettingsController(OrgSettingsService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT','MAINTENANCE')")
    public SettingsResponse get() {
        return SettingsResponse.from(service.current());
    }

    /** Built-in texts used when a template setting is left empty. */
    @GetMapping("/template-defaults")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','ACCOUNTANT','MAINTENANCE')")
    public java.util.Map<String, String> templateDefaults() {
        return OrgSettingsService.defaults();
    }

    @PutMapping
    @PreAuthorize("hasRole('OWNER')")
    public SettingsResponse update(@Valid @RequestBody SettingsRequest request) {
        return SettingsResponse.from(service.update(request));
    }
}
