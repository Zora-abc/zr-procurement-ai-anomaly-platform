# MCP Server 接入说明

将本平台的数据分析能力以 [Model Context Protocol](https://modelcontextprotocol.io/)（MCP）标准暴露给 Claude Code、Cursor、TRAE 等 AI 编码工具，让助手可以直接查询驾驶舱指标、异常台账、数据表结构，以及配套知识库系统的文档清单、证据检索、带引用问答与评测指标。

## 设计要点

- **零第三方依赖**：基于 Python 标准库手写 JSON-RPC 2.0 over stdio 协议帧，包含 `initialize` 握手、`tools/list`、`tools/call`、`ping` 与通知消息处理，不依赖任何 MCP SDK，便于审阅与离线运行。
- **工具集只读**：仅注册 9 个查询类工具（采购平台 4 个 + 知识库 5 个），不暴露导入、上传、删除、状态流转、确认执行、运行评测等写接口；知识库客户端另设方法 + 路径白名单，从工具集与传输层双重延续「AI 不执行写操作」的安全约定。
- **凭据环境变量注入**：通过环境变量传入两套后端地址与访问凭据，源码、文档与版本库不含任何账号或密钥。

## 工具清单

| 工具名 | 对应后端接口 | 说明 |
|---|---|---|
| `get_dashboard_overview` | `GET /api/dashboard/overview` | 驾驶舱 KPI 与图表概览 |
| `list_anomaly_records` | `GET /api/anomaly/list` | 异常台账分页筛选 |
| `get_schema_meta` | `GET /api/schema/meta` | 问数可用的表结构元数据 |
| `preview_nl_query` | `POST /api/ai/query/preview` | 自然语言 → 只读 SQL 预览（经五重护栏，仅预览不执行） |
| `get_kb_stats` | `GET /api/kb/stats` | 知识库文档/分块/问答/拒答率概览 |
| `list_kb_documents` | `GET /api/kb/documents` | 已入库文档清单与索引状态 |
| `search_kb_chunks` | `POST /api/kb/search` | 混合检索调试（向量/BM25/RRF/最终分，不调用生成模型） |
| `ask_kb_question` | `POST /api/kb/ask` | 带 `[编号]` 引用与原文溯源的回答；库外问题拒答（仅审计留痕，不修改业务数据） |
| `list_kb_eval_runs` | `GET /api/kb/eval/runs` | 离线评测批次与三策略指标对照 |

## 环境变量

| 变量 | 说明 | 默认值 |
|---|---|---|
| `ZR_API_BASE_URL` | 采购平台后端地址 | `http://127.0.0.1:8080` |
| `ZR_KB_API_BASE_URL` | 知识库后端地址（无鉴权） | `http://127.0.0.1:8081` |
| `ZR_API_TOKEN` | 已有 JWT；设置后跳过登录 | 空 |
| `ZR_API_USERNAME` | 用户名（与密码配套，启动时自动登录换取 JWT） | 空 |
| `ZR_API_PASSWORD` | 密码 | 空 |

> 认证优先级：先读 `ZR_API_TOKEN`，为空时用 `ZR_API_USERNAME` + `ZR_API_PASSWORD` 调用登录接口获取并缓存 JWT。三者均留空时工具返回 401 提示，不会泄露凭据。

## 本地验证

```bash
# 1. 离线自检：协议握手、工具注册、只读性断言（无需后端）
python mcp-server/mcp_server.py --selftest

# 2. 端到端联调（先启动两套后端，再注入凭据；知识库后端无鉴权）
set ZR_API_BASE_URL=http://127.0.0.1:8080
set ZR_KB_API_BASE_URL=http://127.0.0.1:8081
set ZR_API_USERNAME=<用户名>
set ZR_API_PASSWORD=<密码>
python mcp-server/smoke_test.py    # 以真实 MCP 客户端方式拉起子进程，跑通全部 9 个只读工具
```

`smoke_test.py` 会模拟标准 MCP 客户端：拉起服务子进程、完成 `initialize` 与 `tools/list` 握手，随后逐个调用 9 个工具并校验返回，凭据从环境变量读取、不打印到输出。

## 接入 AI 编码工具

先将 `mcp-config.example.json` 中的脚本路径改为本机绝对路径，再按目标工具的方式注册：

- **Claude Code**：`claude mcp add procurement-data -- python <绝对路径>/mcp_server.py`，并通过环境变量传入凭据；或写入项目 `.mcp.json`。
- **Cursor**：Settings → MCP → Add new MCP Server，类型选 `command`，命令填 `python <绝对路径>/mcp_server.py`。
- **TRAE**：在 MCP 配置中添加 `mcpServers.procurement-data` 条目，格式见示例文件。

配置示例见 [mcp-config.example.json](mcp-config.example.json)，完整规范见 [docs/MCP与AI-Coding规范.md](../docs/MCP与AI-Coding规范.md)。
