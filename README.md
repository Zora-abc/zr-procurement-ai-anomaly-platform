# 采购商品数据智能分析与异常跟进平台

> 面向采购 / 运营中后台的数据智能分析系统：上传商品后台导出的 Excel/CSV 自动解析入库，通过自然语言提问生成受安全护栏约束的只读 SQL 并以图表展示，操作失败记录自动归入异常台账，支持状态流转、处理备注与 Excel/PDF 导出。

---

## 核心能力

| 能力 | 说明 |
|---|---|
| Text-to-SQL 五重安全护栏 | 只读白名单 → AST 语法树校验(JSqlParser) → 表白名单 → 强制 LIMIT → EXPLAIN 预检，任一不通过即拦截并留痕 |
| AI 不执行写操作 | SQL 生成后仅做结果预览 + 人工确认，且问数使用独立只读数据库账号，从权限层再兜底 |
| 异常业务闭环 | 新增/修改/删除失败自动分类入库 → 待处理台账 → 状态机流转 → 处理备注 → Excel/PDF 报表 |
| 数据导入工程化 | EasyExcel 流式解析、模板下载、字段校验、批次事务、幂等去重、错误行明细回执 |
| 模型可插拔 | 抽象 `ZrLlmClient`，支持 DeepSeek / 通义千问 / 本地 Ollama，通过配置切换 |
| MCP 与 AI Coding 规范 | 标准库手写 MCP Server（9 个只读工具，覆盖采购分析与配套知识库检索/引用问答/评测指标）；`CLAUDE.md` / Cursor / TRAE 三套项目 Rules 沉淀工程规范 |

---

## 技术栈

| 层次 | 技术 |
|---|---|
| 前端 | Vue 3 + Vite + Element Plus + ECharts + Pinia + Vue Router |
| 后端 | Spring Boot 3.2 + MyBatis-Plus 3.5 + Spring Security + JWT + Validation |
| 数据库 | MySQL 8.0（库 `zr_procurement_ai_db`） |
| 表格处理 | EasyExcel 4.x（导入导出）、Python 标准库（样例数据生成） |
| SQL 安全 | JSqlParser（AST 只读校验） |
| AI 服务 | Java HttpClient 调用 DeepSeek / 通义千问 / Ollama（OpenAI 兼容协议） |
| 报表 | EasyExcel（xlsx）+ iText 8（PDF，含中文字体） |
| 部署与 CI | Docker Compose、GitHub Actions、Nginx |

---

## 目录结构

```
zr-procurement-ai-anomaly-platform/
├── sql/
│   └── zr_procurement_ai_db.sql        # 建库建表 + 元数据 + 初始化数据
├── scripts/
│   ├── generate_demo_data.py           # 生成样例 CSV 导入文件
│   ├── ai_mock_server.py               # 本地 OpenAI 兼容服务（HTTP 链路联调）
│   ├── run-with-deepseek.bat           # 以 DeepSeek 启动后端
│   └── run-with-qwen.bat               # 以通义千问启动后端
├── mcp-server/                         # 标准库实现的 MCP Server（stdio JSON-RPC，只读工具集）
│   ├── mcp_server.py                   # 服务主程序（含 --selftest 自检）
│   ├── mcp-config.example.json         # 各 AI 编码工具接入配置示例
│   └── README.md                       # 接入说明
├── CLAUDE.md                           # Claude Code 项目规则
├── .cursor/rules/project.mdc           # Cursor 项目规则
├── .trae/rules/project_rules.md        # TRAE 项目规则
├── backend/                            # Spring Boot 后端
│   └── src/main/java/com/zr/procurement/
│       ├── common/                     # 统一响应、异常、错误码
│       ├── config/                     # 数据源、MyBatis-Plus、Security、CORS
│       ├── security/                   # JWT 工具、登录过滤器
│       ├── entity/ mapper/ dto/ vo/    # 实体与数据传输对象
│       ├── service/ service/impl/      # 业务：导入 / 问数 / 护栏 / 异常 / 报表
│       └── controller/                 # REST 接口
├── frontend/                           # Vue3 前端
│   └── src/
│       ├── api/ router/ store/ styles/ layout/
│       ├── views/                      # 登录 / 驾驶舱 / 导入 / 问数 / 台账 / 报表 / 设置
│       └── components/                 # SQL 确认弹窗 / 异常详情抽屉
├── docs/                               # 运维与接口文档
│   ├── AI模型联调指南.md                # DeepSeek / 通义千问 / Ollama 切换与验证
│   └── 采购商品操作明细_样例.csv         # 样例导入数据
├── docker-compose.yml                  # 一键启动 MySQL + 后端 + 前端
├── .env.example                        # 环境变量模板（密码不入库）
├── .github/workflows/ci.yml            # 后端单测 + 前端构建 CI
├── backend/Dockerfile                  # 后端多阶段镜像
├── frontend/Dockerfile                 # 前端构建 + Nginx 镜像
├── frontend/nginx.conf                 # 静态资源与 /api 反向代理
└── README.md
```

---

## 部署与启动

### 1. 初始化数据库
```bash
mysql -uroot -p < sql/zr_procurement_ai_db.sql
```
> 脚本会新建数据库 `zr_procurement_ai_db`（如已存在请先确认），并写入表结构、AI 元数据与初始化数据。

### 2. 配置管理员账号与密钥（生产环境务必设置）

所有敏感配置均通过环境变量注入，不写入配置文件、不提交到代码仓库：

| 环境变量 | 说明 | 默认值 |
|---|---|---|
| `ZR_ADMIN_USERNAME` | 管理员用户名 | `admin` |
| `ZR_ADMIN_PASSWORD` | 管理员密码（生产环境请设置强密码） | 见 `application.yml` 内置初始值 |
| `ZR_JWT_SECRET` | JWT 签名密钥（生产环境请替换为随机长串） | 见 `application.yml` 内置值 |
| `ZR_AI_PROVIDER` | 模型提供方：`deepseek` / `qwen` / `ollama` / `mock` | `mock` |
| `DEEPSEEK_API_KEY` | DeepSeek 密钥 | 空 |
| `QWEN_API_KEY` | 通义千问密钥 | 空 |

管理员账号仅在首次启动时创建，已存在时不会覆盖密码，修改密码请直接更新数据库中的 `sys_user` 表。

### 3. 配置 AI 模型
```bash
# DeepSeek
set ZR_AI_PROVIDER=deepseek
set DEEPSEEK_API_KEY=sk-你的密钥
scripts\run-with-deepseek.bat

# 或通义千问
set ZR_AI_PROVIDER=qwen
set QWEN_API_KEY=sk-你的密钥
scripts\run-with-qwen.bat
```
> 详细切换、验证与排错见 **[docs/AI模型联调指南.md](docs/AI模型联调指南.md)**。

### 4. 启动后端与前端
```bash
cd backend && mvn spring-boot:run     # 默认端口 8080
cd frontend && npm install && npm run dev   # 默认端口 5173，/api 代理到 8080
```
生产部署建议执行 `npm run build` 生成静态资源，由 Nginx 托管并将 `/api` 反向代理到后端 `8080`。

### 5. Docker Compose 一键启动（推荐）

需要本机安装 Docker Engine 与 Docker Compose v2：

```bash
cp .env.example .env
# 编辑 .env，填写 DB_PASSWORD、ZR_JWT_SECRET、ZR_ADMIN_PASSWORD（均不入库）
docker compose up -d --build
```

启动后访问 `http://localhost:5173`（前端由 Nginx 托管并将 `/api` 反向代理到后端 `8080`）；MySQL 映射在 `3307` 端口以避免与本机 MySQL 冲突，数据库在容器首次初始化时自动执行 `sql/` 建表脚本。

```bash
docker compose ps              # 查看服务状态与健康检查
docker compose logs -f backend # 查看后端日志
docker compose down            # 停止服务（数据卷保留）
```

国内构建如 npm 较慢，可在 `.env` 中设置 `NPM_REGISTRY=https://registry.npmmirror.com`。

### 6. 生成样例导入文件（可选）
```bash
python scripts/generate_demo_data.py
```
生成 `docs/采购商品操作明细_样例.csv`，可在「数据导入」页上传验证功能。

---

## 核心 API 一览

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/login` | 登录，返回 JWT |
| GET | `/api/dashboard/overview` | 驾驶舱 KPI 与图表数据 |
| GET | `/api/import/template` | 下载导入模板 |
| POST | `/api/import/upload` | 上传并解析 Excel/CSV |
| GET | `/api/import/batches` | 导入批次历史 |
| POST | `/api/ai/query/preview` | 自然语言 → 生成 SQL 并做五重护栏校验 + 前 10 行预览 |
| POST | `/api/ai/query/confirm` | 人工确认后执行已预览 SQL |
| GET | `/api/anomaly/list` | 异常台账分页筛选 |
| POST | `/api/anomaly/{id}/transition` | 状态流转 + 处理备注 |
| GET | `/api/anomaly/export-excel` | 导出异常 Excel |
| GET | `/api/anomaly/export-pdf` | 导出异常汇总 PDF |
| GET | `/api/schema/meta` | 查看 AI 可用的表结构元数据 |

---

## 安全设计说明

1. **生成层**：Prompt 明确只允许单条 `SELECT`，输出结构化 JSON，禁止臆造字段。
2. **校验层**：`ZrSqlGuard` 用 JSqlParser 解析 AST，逐级检查只读性、表白名单、LIMIT 与危险函数，并剥离字符串字面量避免误判。
3. **执行层**：问数使用只读数据源连接（仅 `SELECT` 权限），强制 `LIMIT 200`。
4. **交互层**：必须先预览、人工点击确认才执行，所有问答写入 `nl_query_log` 可追溯。
5. **认证层**：JWT 鉴权 + 管理员凭据环境变量化，敏感配置不进入代码仓库。

---

## 相关文档

- [AI 模型联调指南（DeepSeek / 通义千问 / Ollama）](docs/AI模型联调指南.md)
- [MCP 与 AI Coding 研发规范](docs/MCP与AI-Coding规范.md) ｜ [MCP Server 接入说明](mcp-server/README.md)
