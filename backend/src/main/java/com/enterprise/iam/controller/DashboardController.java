package com.enterprise.iam.controller;

import com.enterprise.iam.dto.DashboardDtos.DashboardResponse;
import com.enterprise.iam.security.IamUserPrincipal;
import com.enterprise.iam.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Headline numbers, login activity and recent security events")
    @PreAuthorize("hasAuthority('DASHBOARD_READ')")
    @GetMapping
    public DashboardResponse overview(@AuthenticationPrincipal IamUserPrincipal actor) {
        return dashboardService.overview(actor);
    }
}
