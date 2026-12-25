package com.zr.procurement.controller;

import com.zr.procurement.common.ZrResult;
import com.zr.procurement.dto.AiConfirmRequest;
import com.zr.procurement.dto.AiQueryRequest;
import com.zr.procurement.service.ZrAiQueryService;
import com.zr.procurement.vo.AiQueryPreviewVO;
import com.zr.procurement.vo.QueryResultVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * zr · AI 智能问数接口（预览 + 人工确认两段式）
 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiQueryController {
    private final ZrAiQueryService aiQueryService;

    @PostMapping("/query/preview")
    public ZrResult<AiQueryPreviewVO> preview(@Valid @RequestBody AiQueryRequest req, Authentication auth) {
        Long userId = null;
        try { userId = Long.valueOf(auth.getName()); } catch (Exception ignored) {}
        return ZrResult.ok(aiQueryService.preview(req, userId));
    }

    @PostMapping("/query/confirm")
    public ZrResult<QueryResultVO> confirm(@Valid @RequestBody AiConfirmRequest req, Authentication auth) {
        Long userId = null;
        try { userId = Long.valueOf(auth.getName()); } catch (Exception ignored) {}
        return ZrResult.ok(aiQueryService.confirm(req, userId));
    }
}
