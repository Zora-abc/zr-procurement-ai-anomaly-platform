# 项目开发规范（AI Coding Rules）

> 本文件供 Claude Code 等 AI 编码助手在本仓库内工作时自动加载，用于保持架构一致性与安全红线。

## 1. 项目定位

采购商品数据智能分析与异常跟进平台：上传商品后台导出的 Excel/CSV 自动解析入库，基于自然语言生成受安全护栏约束的只读 SQL 并以图表展示，操作失败记录自动归入异常台账，支持状态流转、处理备注与 Excel/PDF 导出。

## 2. 技术栈

- 前端：Vue 3 + Vite + Element Plus + ECharts + Pinia + Vue Router
- 后端：Spring Boot 3.2 + MyBatis-Plus 3.5 + Spring Security + JWT + Validation
- 数据库：MySQL 8.0；问数使用独立只读数据源（仅 SELECT 权限）
- 解析与报表：EasyExcel（导入导出）、JSqlParser（AST 只读校验）、iText 8（中文 PDF）
- AI：Java HttpClient 走 OpenAI 兼容协议，支持 DeepSeek / 通义千问 / Ollama / 本地 Mock，可插拔
- 工具链：Python 标准库脚本（样例数据生成、OpenAI 兼容模拟服务、MCP Server）

## 3. 目录结构

```
sql/                 建库建表、元数据与初始化数据
scripts/             数据生成、模拟服务、启动脚本、MCP Server
backend/src/main/java/.../  common config security entity mapper dto vo service controller
frontend/src/         api router store styles layout views components
mcp-server/           基于标准库实现的 MCP Server（stdio JSON-RPC）
docs/                 运维、模型联调与 AI 编码规范文档
```

## 4. 架构与编码约定

- 分层：Controller 只做参数校验与响应包装；业务逻辑在 Service；数据访问在 Mapper；禁止在 Controller 写业务 SQL。
- 统一响应：所有 REST 接口返回统一结构 `code / message / data / timestamp`，成功 `code=200`，异常用全局处理器转为统一错误码。
- DTO / VO 分离：入参用 DTO（含 Validation 注解），出参用 VO；实体不直接暴露给前端。
- 命名：Java 采用驼峰，常量全大写下划线；前端组件 PascalCase，组合式 API + `<script setup>`。
- 事务：导入、状态流转等涉及多表写入的操作加 `@Transactional`。
- 中文注释与提示文案保持简洁专业，不夹杂与业务无关的个人标识。

## 5. 安全红线（务必遵守）

1. **AI 只生成并只执行只读 SQL**：任何情况下不得让大模型输出或执行 `INSERT / UPDATE / DELETE / DROP / ALTER / TRUNCATE` 等写语句。
2. **五重护栏不可绕过**：只读关键字 → JSqlParser AST 判定真实语句类型 → 表白名单 → 强制 LIMIT → EXPLAIN 预检；校验前先剥离字符串字面量，避免合法条件被误杀（如 `op_type='DELETE'`）。
3. **两段式交互**：自然语言问数必须先 `preview` 返回前 10 行与 `previewToken`，用户确认后才 `confirm`；`previewToken` 绑定已校验 SQL，确认时二次校验，禁止前端回传 SQL 直接执行。
4. **纵深防御**：问数走只读数据源账号，即使应用层护栏被绕过也无法写库。
5. **凭据零入库**：管理员账号密码、JWT 密钥、模型 API Key 一律通过环境变量注入，禁止写进配置文件、源码、日志或提交到版本库。
6. **MCP 工具集只读**：新增 MCP 工具时延续最小权限原则，只暴露查询类能力，不暴露导入、流转、确认执行、上传、删除、运行评测等写接口；知识库侧 POST 路径需在只读白名单内。

## 6. 常用验证命令

```bash
# 后端单元测试（护栏用例）
cd backend && mvn test

# 前端构建
cd frontend && npm run build

# MCP Server 离线自检（协议握手 / 工具注册 / 只读性断言）
python mcp-server/mcp_server.py --selftest
```

## 7. 提交前检查

- 不提交任何密钥、token、密码或本地覆盖配置（见 `.gitignore`）。
- 不提交与业务无关的个人信息或宣传性表述。
- 变更安全护栏、数据源或认证逻辑时，必须补充或更新对应单元测试。
