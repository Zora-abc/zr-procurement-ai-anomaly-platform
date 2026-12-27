# MCP 与 AI Coding 研发规范

> 说明本项目如何把业务系统接入 MCP（Model Context Protocol），以及如何通过项目级 Rules 让 AI 编码工具稳定、安全地协同开发。

## 一、整体思路

把「AI 辅助研发」拆成两条互补的线：

1. **AI 使用系统（MCP Server）**：把平台与配套知识库系统的只读查询能力标准化为 MCP 工具，使 Claude Code / Cursor / TRAE 等助手能直接对接内部系统与模型，完成「问数 → 看板 → 台账」与「文档检索 → 引用溯源 → 指标对照」的 Agent 工作流。
2. **AI 编写代码（项目 Rules）**：通过 `CLAUDE.md`、`.cursor/rules/project.mdc`、`.trae/rules/project_rules.md` 沉淀架构、分层、安全红线与验证命令，让 AI 在维护本项目时遵守统一约定，减少幻觉与越权改动。

## 二、MCP 协议实现

`mcp-server/mcp_server.py` 采用 stdio 传输、逐行 JSON-RPC 2.0 帧，不依赖第三方 SDK，自行实现：

| 方法 | 作用 |
|---|---|
| `initialize` | 协议版本协商、能力声明（`tools`）、服务元信息 |
| `notifications/initialized` | 客户端就绪通知（无应答） |
| `tools/list` | 返回工具名称、描述与 JSON Schema 入参定义 |
| `tools/call` | 白名单分发工具，包装为 `content + isError` 结构 |
| `ping` | 健康检查 |

标准错误码覆盖解析错误（-32700）、非法请求（-32600）、方法不存在（-32601）、参数错误（-32602）与内部错误（-32603）。

## 三、工具集与安全设计

| 工具 | 后端接口 | 权限 |
|---|---|---|
| `get_dashboard_overview` | `GET /api/dashboard/overview` | 只读 |
| `list_anomaly_records` | `GET /api/anomaly/list` | 只读 |
| `get_schema_meta` | `GET /api/schema/meta` | 只读 |
| `preview_nl_query` | `POST /api/ai/query/preview` | 只读预览 |
| `get_kb_stats` | `GET /api/kb/stats` | 只读 |
| `list_kb_documents` | `GET /api/kb/documents` | 只读 |
| `search_kb_chunks` | `POST /api/kb/search` | 只读检索 |
| `ask_kb_question` | `POST /api/kb/ask` | 只读问答（审计留痕） |
| `list_kb_eval_runs` | `GET /api/kb/eval/runs` | 只读 |

- **最小权限**：只暴露查询类工具，不注册导入、上传、删除、状态流转、确认执行、运行评测等写接口；`preview_nl_query` 仅调用预览，结果确认仍由平台前端完成。
- **纵深防御**：自然语言问数在服务端仍经过五重 SQL 护栏与只读数据源；知识库客户端另设方法 + POST 路径白名单，拒绝上传/删除/评测运行；`--selftest` 内置只读性断言，从测试层面防止误加写工具。
- **凭据隔离**：JWT 由环境变量注入，自动登录换取后仅缓存在进程内，不写源码、不打印日志；知识库后端无鉴权，独立地址配置。

## 四、项目 Rules 文件

| 文件 | 生效工具 |
|---|---|
| `CLAUDE.md` | Claude Code（仓库根目录自动加载） |
| `.cursor/rules/project.mdc` | Cursor（alwaysApply） |
| `.trae/rules/project_rules.md` | TRAE |

三份规范内容一致，覆盖：项目定位与技术栈、目录结构与分层约定、统一响应体、五重 SQL 护栏与两段式确认等安全红线、环境变量注入要求、构建与自检命令、提交前检查。

## 五、快速上手

```bash
# 离线自检（无需后端）
python mcp-server/mcp_server.py --selftest

# 阅读接入说明与配置示例
#   mcp-server/README.md
#   mcp-server/mcp-config.example.json
```

将 `mcp-config.example.json` 的脚本路径替换为绝对路径、填入凭据后，即可在 Claude Code / Cursor / TRAE 中注册使用。
