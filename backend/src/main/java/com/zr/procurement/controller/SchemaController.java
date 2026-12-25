package com.zr.procurement.controller;

import com.zr.procurement.common.ZrResult;
import com.zr.procurement.entity.SchemaMeta;
import com.zr.procurement.mapper.SchemaMetaMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/schema")
@RequiredArgsConstructor
public class SchemaController {
    private final SchemaMetaMapper schemaMetaMapper;

    @GetMapping("/meta")
    public ZrResult<List<SchemaMeta>> meta() {
        return ZrResult.ok(schemaMetaMapper.selectList(null));
    }
}
