package com.zr.procurement.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zr.procurement.common.ZrResult;
import com.zr.procurement.dto.AnomalyQueryDTO;
import com.zr.procurement.dto.AnomalyTransitionDTO;
import com.zr.procurement.entity.AnomalyRecord;
import com.zr.procurement.service.ZrAnomalyService;
import com.zr.procurement.service.ZrReportService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/anomaly")
@RequiredArgsConstructor
public class AnomalyController {
    private final ZrAnomalyService anomalyService;
    private final ZrReportService reportService;

    @GetMapping("/list")
    public ZrResult<IPage<AnomalyRecord>> list(AnomalyQueryDTO q) {
        return ZrResult.ok(anomalyService.list(q));
    }

    @GetMapping("/detail/{id}")
    public ZrResult<Map<String, Object>> detail(@PathVariable Long id) {
        return ZrResult.ok(anomalyService.detail(id));
    }

    @PostMapping("/{id}/transition")
    public ZrResult<AnomalyRecord> transition(@PathVariable Long id,
                                              @Valid @RequestBody AnomalyTransitionDTO dto,
                                              Authentication auth) {
        return ZrResult.ok(anomalyService.transition(id, dto, auth.getName()));
    }

    @GetMapping("/export-excel")
    public void exportExcel(AnomalyQueryDTO q, HttpServletResponse resp) throws Exception {
        resp.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        resp.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode("采购异常台账.xlsx", StandardCharsets.UTF_8));
        reportService.exportExcel(q, resp.getOutputStream());
    }

    @GetMapping("/export-pdf")
    public void exportPdf(AnomalyQueryDTO q, HttpServletResponse resp) throws Exception {
        resp.setContentType("application/pdf");
        resp.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode("采购异常汇总报告.pdf", StandardCharsets.UTF_8));
        reportService.exportPdf(q, resp.getOutputStream());
    }
}
