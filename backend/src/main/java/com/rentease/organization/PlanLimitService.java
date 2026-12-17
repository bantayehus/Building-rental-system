package com.rentease.organization;

import com.rentease.common.ApiException;
import com.rentease.platform.SubscriptionPlan;
import com.rentease.property.BuildingRepository;
import com.rentease.property.UnitRepository;
import com.rentease.security.CurrentUser;
import org.springframework.stereotype.Service;

/** Enforces the limits of the organization's subscription plan. */
@Service
public class PlanLimitService {

    private final OrganizationRepository organizations;
    private final BuildingRepository buildings;
    private final UnitRepository units;

    public PlanLimitService(OrganizationRepository organizations, BuildingRepository buildings, UnitRepository units) {
        this.organizations = organizations;
        this.buildings = buildings;
        this.units = units;
    }

    /** Buildings are limited by the licences in the owner's agreement; more can be bought on the Subscription page. */
    public void checkCanAddBuilding() {
        Organization org = organizations.findById(CurrentUser.orgId()).orElseThrow(() -> ApiException.notFound("Organization"));
        Integer max = org.getLicensedBuildings();
        if (max != null && buildings.count() >= max) {
            throw ApiException.conflict("BUILDING_LICENCE_LIMIT", "Your agreement covers " + max
                    + " building(s). Pay for an additional building on the Subscription page to add more.");
        }
    }

    public void checkCanAddUnit() {
        Integer max = plan().getMaxUnits();
        if (max != null && units.count() >= max) {
            throw ApiException.conflict("PLAN_LIMIT_REACHED", "Your plan allows " + max + " unit(s). Upgrade your plan to add more.");
        }
    }

    private SubscriptionPlan plan() {
        Organization org = organizations.findById(CurrentUser.orgId()).orElseThrow(() -> ApiException.notFound("Organization"));
        if (org.getPlan() == null) {
            SubscriptionPlan unlimited = new SubscriptionPlan();
            return unlimited;
        }
        return org.getPlan();
    }
}
