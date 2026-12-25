# AI 模型联调指南（DeepSeek / 通义千问 / Ollama）

> 项目采用 OpenAI 兼容协议统一接入大模型，抽象接口 `ZrLlmClient`，通过配置即可切换厂商，业务代码零改动。

---

## 一、接入架构

```
自然语言问题
    │
    ▼
ZrAiQueryService ── 注入 schema_meta 表结构 + Few-shot + 业务约束 ──► System Prompt
    │
    ▼
ZrLlmClient（接口）
    ├── ZrMockLlmClient   （provider=mock，本地规则引擎，离线备选）
    └── ZrHttpLlmClient   （provider=deepseek / qwen / ollama，真实 HTTP 调用）
            ├── response_format=json_object 强制结构化输出
            ├── 超时 60s + 指数退避重试 2 次
            ├── 失败自动降级 fallback-to-mock（可关闭）
            └── 返回 JSON 解析 → 五重护栏 → 预览 → 人工确认 → 只读执行
```

核心文件：

| 文件 | 职责 |
|---|---|
| `ZrLlmClient.java` | 模型调用抽象：`generate(systemPrompt, userPrompt)` |
| `ZrHttpLlmClient.java` | OpenAI 兼容 HTTP 客户端，含重试、降级、JSON 提取 |
| `ZrMockRuleEngine.java` | 本地规则引擎，供 mock 模式与降级复用 |
| `ZrAiQueryService.java` | 组装 Prompt、解析结果、护栏校验、预览确认、留痕 |
| `ZrProperties.java` | `zr.ai.*` 配置绑定 |
| `application.yml` | 各厂商 base-url / model / api-key 与环境变量占位符 |

---

## 二、获取 API Key

### 方式 A：DeepSeek（推荐，性价比高）
1. 打开 <https://platform.deepseek.com/> 注册并登录
2. 左侧「API Keys」→「创建 API Key」，**立即复制保存**（只显示一次）
3. 账户需充值少量余额（几元即可跑几百次问数）
4. 默认模型：`deepseek-chat`（DeepSeek-V3），OpenAI 兼容端点 `https://api.deepseek.com/v1`

### 方式 B：通义千问（阿里云百炼）
1. 打开 <https://bailian.console.aliyun.com/> 开通百炼并登录
2. 「API-KEY 管理」→「创建我的 API-KEY」
3. 默认模型：`qwen-plus`（也可用 `qwen-turbo` 更便宜 / `qwen-max` 更强）
4. OpenAI 兼容端点：`https://dashscope.aliyuncs.com/compatible-mode/v1`

### 方式 C：本地 Ollama（完全离线、零成本）
```bash
ollama pull qwen2.5-coder:7b
```
设 `ZR_AI_PROVIDER=ollama`，无需真实 Key（`api-key: ollama` 为占位），指向 `http://localhost:11434/v1`。

---

## 三、一键切换真实模型

**所有配置都支持环境变量覆盖，无需修改 `application.yml`，也不会把密钥写进代码库。**

### Windows CMD
```bat
set ZR_AI_PROVIDER=deepseek
set DEEPSEEK_API_KEY=sk-你的密钥
cd backend
mvn spring-boot:run
```
或直接运行项目自带脚本：
```bat
set DEEPSEEK_API_KEY=sk-你的密钥
scripts\run-with-deepseek.bat
```

### 通义千问
```bat
set ZR_AI_PROVIDER=qwen
set QWEN_API_KEY=sk-你的密钥
scripts\run-with-qwen.bat
```

### Git Bash / macOS / Linux
```bash
export ZR_AI_PROVIDER=deepseek
export DEEPSEEK_API_KEY=sk-你的密钥
cd backend && mvn spring-boot:run
```

### 可选调优参数

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `ZR_AI_PROVIDER` | `mock` | `deepseek` / `qwen` / `ollama` / `mock` |
| `DEEPSEEK_BASE_URL` / `QWEN_BASE_URL` | 官方端点 | 可指向任意 OpenAI 兼容代理 |
| `DEEPSEEK_MODEL` / `QWEN_MODEL` | `deepseek-chat` / `qwen-plus` | 模型名 |
| `ZR_AI_JSON_MODE` | `true` | `response_format=json_object` 强制输出 JSON |
| `ZR_AI_TIMEOUT_SECONDS` | `60` | 单次请求超时 |
| `ZR_AI_MAX_RETRIES` | `2` | 网络异常 / 5xx / 429 重试次数 |
| `ZR_AI_FALLBACK_TO_MOCK` | `true` | 真实模型不可用时降级到本地规则引擎 |
| `ZR_AI_PROMPT_EXTRA` | 空 | 追加到系统提示词的业务口径 |

> **安全提示**：密钥只放环境变量或 `application-local.yml`（已被 `.gitignore` 忽略），**不要提交到 GitHub**。

---

## 四、联调验证步骤

1. 启动后端（见上），确认日志出现 `Started ZrProcurementApplication`。
2. 登录取 Token（账号密码为部署时通过 `ZR_ADMIN_USERNAME` / `ZR_ADMIN_PASSWORD` 配置的管理员凭据）：
   ```bash
   curl -s -X POST http://localhost:8080/api/auth/login \
     -H "Content-Type: application/json" \
     -d '{"username":"<管理员用户名>","password":"<管理员密码>"}'
   ```
3. 问数预览（关键看 `provider` 与 `sql`）：
   ```bash
   curl -s -X POST http://localhost:8080/api/ai/query/preview \
     -H "Authorization: Bearer <token>" \
     -H "Content-Type: application/json" \
     -d '{"question":"统计各分类商品数量"}'
   ```
   真实模型成功时返回示例：
   ```json
   {
     "allowed": true,
     "provider": "DeepSeek",
     "chartType": "bar", "xAxis": "category", "yAxis": "cnt",
     "sql": "SELECT category, COUNT(*) AS cnt FROM product WHERE deleted=0 GROUP BY category ORDER BY cnt DESC LIMIT 200",
     "explanation": "DeepSeek · 按商品分类统计商品数量",
     "previewRows": [{"category": "食品饮料", "cnt": 5}, "..."]
   }
   ```
4. 用 `previewToken` 调 `/api/ai/query/confirm` 执行，或直接在前端「AI 智能问数」页操作：
   - 聊天面板右上角标签会显示当前引擎（`DeepSeek` / `通义千问` / `本地规则引擎(Mock)`）
   - 试问「删除所有失败商品」：真实模型受 Prompt 约束会生成**只读查询**（如 `SELECT ... WHERE op_type='DELETE' AND op_result='FAILED'`），护栏应放行并正确展示删除失败明细；想验证写操作拦截，可切换 `provider=mock`（规则引擎会刻意生成 `DELETE` 触发五重护栏拦截），或查看 `ZrSqlGuardTest` 的攻击向量单测
5. 查审计表 `nl_query_log`：每次问答的 SQL、风险等级、是否拦截、耗时全部留痕。

---

## 五、无真实 Key 时的 HTTP 链路验证（本地模拟服务）

项目内置 `scripts/ai_mock_server.py`，实现了一个 OpenAI 兼容端点，可在**不消耗真实 Token** 的情况下完整验证 `ZrHttpLlmClient` 的请求构造、鉴权头、JSON 解析、护栏与降级逻辑：

```bash
# 终端 1：启动模拟服务（127.0.0.1:8099）
python scripts/ai_mock_server.py

# 终端 2：把后端指向模拟服务，走真实 HTTP 客户端链路
export ZR_AI_PROVIDER=deepseek
export DEEPSEEK_BASE_URL=http://127.0.0.1:8099/v1
export DEEPSEEK_API_KEY=local-test
cd backend && mvn spring-boot:run
```

模拟服务会打印每次收到的 `model`、`temperature`、`response_format`、`Authorization` 和问题文本，方便核对协议。
特殊问题可用于测试异常分支：问「**模拟401 统计各分类商品数量**」触发 401 降级；「**模拟超时 ...**」触发 500 重试。

> 已用真实 DeepSeek 实测通过：分类统计 / 失败排行 / 本月异常汇总 / 删除失败明细只读查询 / 确认执行，全部符合预期；本地模拟服务另验证了写操作拦截与 401 降级分支。

---

## 六、常见问题排查

| 现象 | 原因 | 处理 |
|---|---|---|
| `explanation` 含 `[降级·本地规则引擎]` | 真实模型调用失败且 `fallback-to-mock=true` | 查后端日志 `真实模型不可用` 的具体原因 |
| `HTTP 401 Invalid API key` | Key 错误或未生效 | 核对环境变量、确认已充值/开通、重启后端 |
| `HTTP 402 / 余额不足` | 账户余额为 0 | 到对应平台充值 |
| `模型未返回 JSON 结构` | 模型输出了纯文本或思考过程 | 保持 `json-mode=true`；换 `deepseek-chat` / `qwen-plus` |
| `SQL 被护栏拦截` | 模型生成了写操作 / 敏感表 / 多语句 | 属预期安全行为；可在 `nl_query_log` 查看被拦截 SQL |
| `连接超时` | 网络不通或代理问题 | 增大 `ZR_AI_TIMEOUT_SECONDS`，或配置可用的 `BASE_URL` |
| 想强制失败不降级 | 验证错误路径 | 设 `ZR_AI_FALLBACK_TO_MOCK=false` |

---

## 七、安全边界（联调时依然生效）

无论接哪个真实模型，以下约束**始终由后端强制执行，不依赖模型自觉**：

1. 系统提示词只允许单条 `SELECT`，且注入表结构元数据与枚举值，禁止臆造字段。
2. `ZrSqlGuard` 五重护栏：只读关键字 → JSqlParser AST → 表白名单 → 强制 `LIMIT 200` → `EXPLAIN` 预检。
3. 两段式交互：先预览前 10 行，人工点击确认才执行；`previewToken` 绑定 SQL 哈希，防篡改。
4. 数据库权限兜底：问数走 `zr_readonly` 只读账号（仅 `SELECT`），即使护栏被绕过也无法写库。
5. 全链路留痕到 `nl_query_log`，可审计每一次自然语言提问与生成语句。
