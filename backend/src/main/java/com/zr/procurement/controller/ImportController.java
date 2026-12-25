package com.zr.procurement.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zr.procurement.common.ZrResult;
import com.zr.procurement.dto.ImportResultDTO;
import com.zr.procurement.entity.ImportBatch;
import com.zr.procurement.mapper.ImportBatchMapper;
import com.zr.procurement.service.ZrImportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/import")
@RequiredArgsConstructor
public class ImportController {
    private final ZrImportService importService;
    private final ImportBatchMapper batchMapper;

    @GetMapping("/template")
    public void template(HttpServletResponse resp) throws Exception {
        resp.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        resp.setCharacterEncoding("utf-8");
        resp.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode("采购商品操作明细_导入模板.xlsx", StandardCharsets.UTF_8));
        importService.writeTemplate(resp.getOutputStream());
    }

    @PostMapping("/upload")
    public ZrResult<ImportResultDTO> upload(@RequestParam("file") MultipartFile file, Authentication auth) {
        return ZrResult.ok(importService.upload(file, auth.getName()));
    }

    @GetMapping("/batches")
    public ZrResult<List<ImportBatch>> batches() {
        return ZrResult.ok(batchMapper.selectList(Wrappers.<ImportBatch>lambdaQuery()
                .orderByDesc(ImportBatch::getCreateTime).last("LIMIT 30")));
    }

    @GetMapping("/error-file/{fileName:.+}")
    public void errorFile(@PathVariable String fileName, HttpServletResponse resp) throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of("./exports").resolve(fileName).normalize();
        if (!p.startsWith(java.nio.file.Path.of("./exports").normalize()) || !java.nio.file.Files.exists(p)) {
            resp.sendError(404, "文件不存在");
            return;
        }
        resp.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        resp.setHeader("Content-Disposition", "attachment;filename*=utf-8''" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        java.nio.file.Files.copy(p, resp.getOutputStream());
    }
}
