package com.zr.procurement.service;

/**
 * zr · 大模型调用抽象，支持 DeepSeek / 通义千问 / Ollama / Mock 规则引擎
 */
public interface ZrLlmClient {
    /**
     * 返回结构化 JSON 字符串：{"sql": "...", "chartType": "bar|line|pie|table", "xAxis": "...", "yAxis": "...", "explanation": "..."}
     */
    String generate(String systemPrompt, String userPrompt);
}
