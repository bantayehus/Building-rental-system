package com.rentease.platform;

import com.rentease.platform.SubscriptionDtos.PlanResponse;
import com.rentease.setting.PlatformSettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Data the sign-up and login pages need before anyone is signed in. */
@RestController
@RequestMapping("/api/v1/public")
public class PublicController {

    private final SubscriptionPlanRepository plans;
    private final PlatformSettingsService settings;

    public PublicController(SubscriptionPlanRepository plans, PlatformSettingsService settings) {
        this.plans = plans;
        this.settings = settings;
    }

    @GetMapping("/plans")
    public List<PlanResponse> plans() {
        return plans.findByActiveTrueOrderBySortOrderAscNameAsc().stream().map(PlanResponse::from).toList();
    }

    @GetMapping("/settings")
    public Map<String, String> settings() {
        return settings.publicSettings();
    }
}
