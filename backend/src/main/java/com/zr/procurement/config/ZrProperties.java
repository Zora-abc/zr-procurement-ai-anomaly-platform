package com.zr.procurement.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * zr 自定义配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "zr")
public class ZrProperties {
    private Jwt jwt = new Jwt();
    private Admin admin = new Admin();
    private Ai ai = new Ai();
    private SqlGuard sqlGuard = new SqlGuard();
    private Storage storage = new Storage();

    @Data
    public static class Admin {
        private String username = "admin";
        private String password = "admin123";
    }

    @Data
    public static class Jwt {
        private String secret;
        private long expirationMs = 86400000L;
        private String header = "Authorization";
    }

    @Data
    public static class Ai {
        /** deepseek / qwen / ollama / mock */
        private String provider = "mock";
        private Model deepseek = new Model();
        private Model qwen = new Model();
        private Model ollama = new Model();
        /** 是否启用 JSON Schema 输出（response_format=json_object） */
        private boolean jsonMode = true;
        /** HTTP 超时（秒） */
        private int timeoutSeconds = 60;
        /** 失败重试次数 */
        private int maxRetries = 2;
        /** 真实模型调用失败时是否降级到本地规则引擎 */
        private boolean fallbackToMock = true;
        /** 系统提示词追加内容（可选，用于定制业务口径） */
        private String promptExtra = "";

        public Model current() {
            return switch (provider == null ? "mock" : provider.toLowerCase()) {
                case "qwen" -> qwen;
                case "ollama" -> ollama;
                default -> deepseek;
            };
        }

        /** 当前 provider 对应的 API Key 环境变量名，用于给出清晰的配置提示 */
        public String keyEnvName() {
            String p = provider == null ? "" : provider.toLowerCase();
            if ("qwen".equals(p)) return "QWEN_API_KEY";
            if ("ollama".equals(p)) return "OLLAMA_API_KEY";
            return "DEEPSEEK_API_KEY";
        }
    }

    @Data
    public static class Model {
        private String baseUrl;
        private String apiKey;
        private String model;
        private double temperature = 0;
    }

    @Data
    public static class SqlGuard {
        private int maxLimit = 200;
        private int previewRows = 10;
    }

    @Data
    public static class Storage {
        private String uploadDir = "./uploads";
        private String exportDir = "./exports";
    }
}
