package com.zr.procurement.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.config.ZrProperties;
import com.zr.procurement.service.ZrLlmClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * zr · OpenAI 兼容协议大模型客户端（DeepSeek / 通义千问 / 本地 Ollama / 任意兼容端点）
 * <p>
 * 特性：json_object 强制结构化输出、超时与指数退避重试、API Key 缺失提示、
 * 错误脱敏日志、失败可降级到本地规则引擎（fallback-to-mock）。
 * </p>
 */
@Slf4j
@Component("httpLlmClient")
@ConditionalOnExpression("'${zr.ai.provider}' != 'mock'")
@RequiredArgsConstructor
public class ZrHttpLlmClient implements ZrLlmClient {

    private final ZrProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        ZrProperties.Ai ai = props.getAi();
        ZrProperties.Model model = ai.current();
        String provider = ai.getProvider();
        String url = model.getBaseUrl().replaceAll("/$", "") + "/chat/completions";

        // 本地 Ollama 无需真实密钥，其余 provider 必须显式配置 api-key
        boolean needKey = !"ollama".equalsIgnoreCase(provider);
        if (needKey && (model.getApiKey() == null || model.getApiKey().isBlank()
                || model.getApiKey().startsWith("sk-你的"))) {
            String tips = "未配置 " + provider + " API Key。请设置环境变量 " + ai.keyEnvName()
                    + " 或在 application.yml 中填写 zr.ai." + provider + ".api-key";
            log.warn("[zr] {}", tips);
            return fallbackOrThrow(tips, userPrompt);
        }

        // 追加自定义业务提示词
        String sys = systemPrompt + (ai.getPromptExtra() == null || ai.getPromptExtra().isBlank()
                ? "" : "\n补充要求：" + ai.getPromptExtra());

        int retries = Math.max(0, ai.getMaxRetries());
        Exception last = null;
        for (int attempt = 0; attempt <= retries; attempt++) {
            long t0 = System.currentTimeMillis();
            try {
                String raw = doCall(url, model.getModel(), model.getTemperature(),
                        model.getApiKey(), sys, userPrompt, ai.isJsonMode(), ai.getTimeoutSeconds());
                String json = extractJson(raw);
                log.info("[zr] AI 调用成功 provider={} model={} cost={}ms", provider, model.getModel(),
                        System.currentTimeMillis() - t0);
                return json;
            } catch (ZrBizException e) {
                // 401/403/400 等客户端错误无需重试，直接降级或抛出
                if (e.getMessage() != null && e.getMessage().contains("HTTP 4")) {
                    return fallbackOrThrow(e.getMessage(), userPrompt);
                }
                last = e;
                log.warn("[zr] AI 调用第 {} 次失败: {}", attempt + 1, e.getMessage());
            } catch (Exception e) {
                last = e;
                log.warn("[zr] AI 调用第 {} 次异常: {}", attempt + 1, e.getMessage());
            }
            if (attempt < retries) {
                try {
                    Thread.sleep(500L * (attempt + 1));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        return fallbackOrThrow(last == null ? "AI 调用失败" : last.getMessage(), userPrompt);
    }

    /** 执行一次 OpenAI 兼容 chat/completions 请求 */
    private String doCall(String url, String modelName, double temperature, String apiKey,
                          String systemPrompt, String userPrompt, boolean jsonMode, int timeoutSeconds) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", modelName);
        body.put("temperature", temperature);
        body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", userPrompt)));
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(Math.max(10, timeoutSeconds)))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + (apiKey == null ? "" : apiKey))
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                .build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            // 错误响应截断，避免日志过大或泄露敏感信息
            String snippet = resp.body() == null ? "" : resp.body().substring(0, Math.min(400, resp.body().length()));
            throw new ZrBizException(ErrorCode.AI_CALL_ERROR, "HTTP " + resp.statusCode() + " " + snippet);
        }
        JsonNode root = objectMapper.readTree(resp.body());
        JsonNode msg = root.path("choices").path(0).path("message");
        JsonNode content = msg.path("content");
        // 兼容 content 为字符串或内容块数组两种返回格式；忽略 reasoning_content（reasoner 模型）
        String text;
        if (content.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : content) {
                if (part.has("text")) sb.append(part.path("text").asText());
            }
            text = sb.toString();
        } else {
            text = content.asText("");
        }
        if (text.isBlank()) {
            throw new ZrBizException(ErrorCode.AI_CALL_ERROR, "模型返回内容为空（可能触发内容安全或上下文超限）");
        }
        return text;
    }

    /** 从模型输出中提取合法 JSON 对象（容忍 markdown 代码块与前后说明文字） */
    private String extractJson(String raw) {
        String s = raw.trim();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "").trim();
        }
        int a = s.indexOf('{');
        int b = s.lastIndexOf('}');
        if (a < 0 || b <= a) {
            throw new ZrBizException(ErrorCode.AI_CALL_ERROR, "模型未返回 JSON 结构: " + s.substring(0, Math.min(200, s.length())));
        }
        String candidate = s.substring(a, b + 1);
        try {
            objectMapper.readTree(candidate);
            return candidate;
        } catch (Exception e) {
            throw new ZrBizException(ErrorCode.AI_CALL_ERROR, "模型输出 JSON 解析失败: " + e.getMessage());
        }
    }

    /** 按配置降级到本地规则引擎，或直接抛出业务异常 */
    private String fallbackOrThrow(String reason, String userPrompt) {
        if (props.getAi().isFallbackToMock()) {
            log.warn("[zr] 真实模型不可用，降级到本地规则引擎: {}", reason);
            String json = ZrMockRuleEngine.generate(userPrompt);
            try {
                ObjectNode node = (ObjectNode) objectMapper.readTree(json);
                String exp = node.path("explanation").asText("");
                node.put("explanation", "[降级·本地规则引擎] " + exp);
                return node.toString();
            } catch (Exception ignored) {
                return json;
            }
        }
        throw new ZrBizException(ErrorCode.AI_CALL_ERROR, reason);
    }
}
