package com.zr.procurement.controller;

import com.zr.procurement.common.ZrResult;
import com.zr.procurement.service.ZrDashboardService;
import com.zr.procurement.vo.DashboardVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final ZrDashboardService dashboardService;

    @GetMapping("/overview")
    public ZrResult<DashboardVO> overview() {
        return ZrResult.ok(dashboardService.overview());
    }
}
