package com.zr.procurement.service.impl;

import com.zr.procurement.service.ZrLlmClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * zr · 本地规则引擎（Mock 模式）
 * 无需 API Key 即可响应典型问数，并刻意对「删除/修改」类请求生成写语句以触发护栏拦截。
 */
@Slf4j
@Component("mockLlmClient")
@ConditionalOnProperty(name = "zr.ai.provider", havingValue = "mock", matchIfMissing = true)
public class ZrMockLlmClient implements ZrLlmClient {

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        log.info("[zr] Mock AI 收到问题: {}", userPrompt == null ? "" : userPrompt.trim());
        return ZrMockRuleEngine.generate(userPrompt);
    }
}
