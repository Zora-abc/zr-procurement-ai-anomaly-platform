#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
zr · 采购数据分析平台 MCP Server（Model Context Protocol）

基于 stdio 传输的 JSON-RPC 2.0 实现，仅依赖 Python 标准库，不引入任何第三方 SDK，
便于在面试/评审环境中零依赖运行，也体现对 MCP 底层协议机制的理解。

设计原则（与平台安全护栏保持一致）：
  1. 只暴露只读工具：采购驾驶舱、异常台账、元数据、自然语言「预览」问数，
     以及企业知识库的统计、文档清单、证据检索、带引用问答与评测批次查询；
     不暴露导入、上传、删除、状态流转、确认执行、运行评测等写接口，
     从工具集层面延续「AI 不执行写操作」。
  2. 凭据全部经环境变量注入（ZR_API_USERNAME / ZR_API_PASSWORD / ZR_API_TOKEN），
     不写入源码、不打印到日志；知识库后端无鉴权，独立地址配置。
  3. 自然语言问数仅调用 preview 接口，结果预览与人工确认仍由平台前端完成。
  4. 知识库问答仅检索与生成带引用回答，问答过程写入审计日志，不修改文档或评测数据。

使用方式：
  python mcp_server.py             # 以 stdio 方式被 Claude Code / Cursor / TRAE 拉起
  python mcp_server.py --selftest  # 离线自检：校验协议握手、工具注册与只读性

环境变量：
  ZR_API_BASE_URL      采购平台后端地址，默认 http://127.0.0.1:8080
  ZR_API_USERNAME      登录用户名（与 ZR_API_PASSWORD 配套）
  ZR_API_PASSWORD      登录密码
  ZR_API_TOKEN         可选：直接使用已有 JWT，跳过登录
  ZR_KB_API_BASE_URL   知识库后端地址，默认 http://127.0.0.1:8081
"""
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

try:
    sys.stdin.reconfigure(encoding="utf-8")
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
except Exception:
    pass

# zr 协议常量
ZR_PROTOCOL_VERSION = "2024-11-05"
ZR_SERVER_NAME = "procurement-data-mcp"
ZR_SERVER_VERSION = "1.0.0"
ZR_API_BASE = os.environ.get("ZR_API_BASE_URL", "http://127.0.0.1:8080").rstrip("/")
ZR_KB_API_BASE = os.environ.get("ZR_KB_API_BASE_URL", "http://127.0.0.1:8081").rstrip("/")

# 知识库侧仅允许的 POST 查询路径（白名单，禁止上传/删除/评测运行）
ZR_KB_READONLY_POST_ROUTES = frozenset({"/api/kb/search", "/api/kb/ask"})

# JSON-RPC 标准错误码
ZR_ERR_PARSE = -32700
ZR_ERR_REQUEST = -32600
ZR_ERR_METHOD = -32601
ZR_ERR_PARAMS = -32602
ZR_ERR_INTERNAL = -32603


# ---------------------------------------------------------------------------
# 只读工具清单（对外名称与描述均为中性业务表述）
# ---------------------------------------------------------------------------
def zr_tool_definitions():
    return [
        {
            "name": "get_dashboard_overview",
            "description": "获取采购数据分析驾驶舱的 KPI 指标与图表概览数据，只读。",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        {
            "name": "list_anomaly_records",
            "description": "按条件查询异常台账列表（支持状态、异常类型、严重级别、关键字与分页），只读。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "status": {"type": "string", "description": "状态：PENDING / PROCESSING / RESOLVED / IGNORED"},
                    "anomalyType": {"type": "string", "description": "异常类型：CREATE_FAILED / UPDATE_FAILED / DELETE_FAILED"},
                    "severity": {"type": "string", "description": "严重级别：HIGH / MEDIUM / LOW"},
                    "keyword": {"type": "string", "description": "商品名称或 SKU 关键字"},
                    "current": {"type": "integer", "description": "页码，默认 1"},
                    "size": {"type": "integer", "description": "每页条数，默认 10"},
                },
                "additionalProperties": False,
            },
        },
        {
            "name": "get_schema_meta",
            "description": "查看可供自然语言问数使用的数据表结构、字段类型与枚举元数据，只读。",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        {
            "name": "preview_nl_query",
            "description": "将自然语言问题转换为受安全护栏校验的只读 SQL 并返回前 10 行预览与图表建议；仅预览，不执行、不确认、不做任何写操作。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "question": {"type": "string", "description": "业务人员提出的自然语言分析问题"}
                },
                "required": ["question"],
                "additionalProperties": False,
            },
        },
        {
            "name": "get_kb_stats",
            "description": "获取企业知识库的文档数、分块数、问答数、拒答率与平均延迟概览，只读。",
            "inputSchema": {"type": "object", "properties": {}, "additionalProperties": False},
        },
        {
            "name": "list_kb_documents",
            "description": "查询已入库知识文档清单（文件名、类型、分块数、索引状态与分页），只读。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "page": {"type": "integer", "description": "页码，默认 1"},
                    "size": {"type": "integer", "description": "每页条数，默认 20"},
                },
                "additionalProperties": False,
            },
        },
        {
            "name": "search_kb_chunks",
            "description": "对知识库执行混合检索调试，返回向量/BM25/RRF/最终得分、页码与章节，不调用生成模型，只读。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "question": {"type": "string", "description": "检索问题"},
                    "strategy": {"type": "string", "enum": ["VECTOR", "HYBRID", "HYBRID_RERANK"], "description": "检索策略，默认 HYBRID_RERANK"},
                },
                "required": ["question"],
                "additionalProperties": False,
            },
        },
        {
            "name": "ask_kb_question",
            "description": "基于知识库证据生成带 [编号] 引用与原文溯源的回答；库外问题按阈值拒答。仅检索与生成回答，不修改文档或评测数据（问答记入审计日志）。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "question": {"type": "string", "description": "知识库相关问题"},
                    "strategy": {"type": "string", "enum": ["VECTOR", "HYBRID", "HYBRID_RERANK"], "description": "检索策略，默认 HYBRID_RERANK"},
                },
                "required": ["question"],
                "additionalProperties": False,
            },
        },
        {
            "name": "list_kb_eval_runs",
            "description": "查询知识库检索策略的离线评测批次与指标对照（Recall@3/5、MRR、引用与拒答准确率），只读。",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "page": {"type": "integer", "description": "页码，默认 1"},
                    "size": {"type": "integer", "description": "每页条数，默认 20"},
                },
                "additionalProperties": False,
            },
        },
    ]


# ---------------------------------------------------------------------------
# 后端 HTTP 客户端（自动登录并缓存 JWT，凭据仅来自环境变量）
# ---------------------------------------------------------------------------
class ZrBackendClient:
    def __init__(self):
        self._token = os.environ.get("ZR_API_TOKEN", "").strip()

    def _request(self, method, path, body=None, auth=True):
        url = ZR_API_BASE + path
        headers = {"Content-Type": "application/json; charset=utf-8", "Accept": "application/json"}
        if auth and self._token:
            headers["Authorization"] = "Bearer " + self._token
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=15) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            return {"code": e.code, "message": "HTTP " + str(e.code), "data": None}
        except Exception as e:
            return {"code": -1, "message": str(e), "data": None}

    def zr_ensure_token(self):
        if self._token:
            return True
        user = os.environ.get("ZR_API_USERNAME", "").strip()
        pwd = os.environ.get("ZR_API_PASSWORD", "").strip()
        if not user or not pwd:
            return False
        res = self._request("POST", "/api/auth/login", {"username": user, "password": pwd}, auth=False)
        if res.get("code") == 200 and isinstance(res.get("data"), dict):
            self._token = res["data"].get("token", "")
        return bool(self._token)

    def zr_call(self, method, path, body=None):
        if not self.zr_ensure_token():
            return {
                "code": 401,
                "message": "未配置后端访问凭据：请设置 ZR_API_TOKEN 或 ZR_API_USERNAME + ZR_API_PASSWORD",
                "data": None,
            }
        return self._request(method, path, body, auth=True)


ZR_CLIENT = ZrBackendClient()


class ZrKbClient:
    """知识库后端只读客户端：无鉴权，独立地址，路径白名单约束。"""

    @staticmethod
    def _request(method, path, body=None):
        if path.startswith("/api/kb/"):
            if method not in ("GET", "POST"):
                return {"code": 403, "message": "仅允许 GET 与白名单 POST 查询", "data": None}
            if method == "POST" and path not in ZR_KB_READONLY_POST_ROUTES:
                return {"code": 403, "message": "写入类接口不对 MCP 暴露", "data": None}
        url = ZR_KB_API_BASE + path
        headers = {"Content-Type": "application/json; charset=utf-8", "Accept": "application/json"}
        data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as e:
            return {"code": e.code, "message": "HTTP " + str(e.code), "data": None}
        except Exception as e:
            return {"code": -1, "message": str(e), "data": None}


ZR_KB_CLIENT = ZrKbClient()


# ---------------------------------------------------------------------------
# 工具分发（白名单路由，全部只读）
# ---------------------------------------------------------------------------
def zr_dispatch_tool(name, arguments):
    args = arguments or {}
    if name == "get_dashboard_overview":
        return ZR_CLIENT.zr_call("GET", "/api/dashboard/overview")
    if name == "list_anomaly_records":
        allowed = ("status", "anomalyType", "severity", "keyword", "current", "size")
        query = "&".join(
            "{}={}".format(k, urllib.parse.quote(str(args[k])))
            for k in allowed
            if k in args and args[k] not in (None, "")
        )
        path = "/api/anomaly/list" + ("?" + query if query else "")
        return ZR_CLIENT.zr_call("GET", path)
    if name == "get_schema_meta":
        return ZR_CLIENT.zr_call("GET", "/api/schema/meta")
    if name == "preview_nl_query":
        q = args.get("question")
        if not isinstance(q, str) or not q.strip():
            return {"code": 400, "message": "question 不能为空", "data": None}
        return ZR_CLIENT.zr_call("POST", "/api/ai/query/preview", {"question": q.strip()})

    # 知识库只读工具集（独立后端，无鉴权）
    if name == "get_kb_stats":
        return ZR_KB_CLIENT._request("GET", "/api/kb/stats")
    if name in ("list_kb_documents", "list_kb_eval_runs"):
        page = max(1, int(args.get("page", 1) or 1))
        size = max(1, min(100, int(args.get("size", 20) or 20)))
        path = "/api/kb/documents" if name == "list_kb_documents" else "/api/kb/eval/runs"
        return ZR_KB_CLIENT._request("GET", "{}?page={}&size={}".format(path, page, size))
    if name in ("search_kb_chunks", "ask_kb_question"):
        q = args.get("question")
        if not isinstance(q, str) or not q.strip():
            return {"code": 400, "message": "question 不能为空", "data": None}
        strategy = args.get("strategy", "HYBRID_RERANK")
        if strategy not in ("VECTOR", "HYBRID", "HYBRID_RERANK"):
            return {"code": 400, "message": "不支持的检索策略", "data": None}
        path = "/api/kb/search" if name == "search_kb_chunks" else "/api/kb/ask"
        return ZR_KB_CLIENT._request("POST", path, {"question": q.strip(), "strategy": strategy})
    return {"code": 404, "message": "未知工具：" + name, "data": None}


def zr_tool_result(name, arguments):
    """把后端响应包装成 MCP tools/call 的 content 结构。"""
    try:
        resp = zr_dispatch_tool(name, arguments)
        if resp.get("code") == 200:
            text = json.dumps(resp.get("data"), ensure_ascii=False, indent=2)
            return {"content": [{"type": "text", "text": text}], "isError": False}
        text = json.dumps(resp, ensure_ascii=False)
        return {"content": [{"type": "text", "text": text}], "isError": True}
    except Exception as e:
        return {"content": [{"type": "text", "text": "工具执行异常：" + str(e)}], "isError": True}


# ---------------------------------------------------------------------------
# MCP JSON-RPC 2.0 消息路由
# ---------------------------------------------------------------------------
def zr_handle_message(msg):
    """返回 (response_dict_or_None)。notification 类消息返回 None（无响应）。"""
    if not isinstance(msg, dict) or msg.get("jsonrpc") != "2.0":
        return {"jsonrpc": "2.0", "id": None,
                "error": {"code": ZR_ERR_REQUEST, "message": "Invalid Request"}}

    mid = msg.get("id")
    method = msg.get("method")
    params = msg.get("params") or {}

    # 通知：无需应答
    if method in ("notifications/initialized", "notifications/cancelled"):
        return None

    if method == "initialize":
        return {
            "jsonrpc": "2.0", "id": mid,
            "result": {
                "protocolVersion": ZR_PROTOCOL_VERSION,
                "capabilities": {"tools": {"listChanged": False}},
                "serverInfo": {"name": ZR_SERVER_NAME, "version": ZR_SERVER_VERSION},
            },
        }
    if method == "ping":
        return {"jsonrpc": "2.0", "id": mid, "result": {}}
    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": mid, "result": {"tools": zr_tool_definitions()}}
    if method == "tools/call":
        name = params.get("name")
        arguments = params.get("arguments") or {}
        if not isinstance(name, str):
            return {"jsonrpc": "2.0", "id": mid,
                    "error": {"code": ZR_ERR_PARAMS, "message": "tools/call 缺少 name"}}
        return {"jsonrpc": "2.0", "id": mid, "result": zr_tool_result(name, arguments)}
    return {"jsonrpc": "2.0", "id": mid,
            "error": {"code": ZR_ERR_METHOD, "message": "Method not found: " + str(method)}}


def zr_serve_stdio():
    """标准 MCP stdio 循环：逐行读取 JSON-RPC 请求并逐行写回应答。"""
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            msg = json.loads(line)
        except Exception:
            resp = {"jsonrpc": "2.0", "id": None,
                    "error": {"code": ZR_ERR_PARSE, "message": "Parse error"}}
            sys.stdout.write(json.dumps(resp, ensure_ascii=False) + "\n")
            sys.stdout.flush()
            continue
        resp = zr_handle_message(msg)
        if resp is not None:
            sys.stdout.write(json.dumps(resp, ensure_ascii=False) + "\n")
            sys.stdout.flush()


def zr_selftest():
    """离线自检：不连后端，校验协议握手、工具注册与只读性断言。"""
    init = zr_handle_message({"jsonrpc": "2.0", "id": 1, "method": "initialize", "params": {}})
    assert init["result"]["protocolVersion"] == ZR_PROTOCOL_VERSION
    assert init["result"]["capabilities"]["tools"]

    tools = zr_handle_message({"jsonrpc": "2.0", "id": 2, "method": "tools/list", "params": {}})
    names = [t["name"] for t in tools["result"]["tools"]]
    assert len(names) == 9, names
    # 只读性断言：不允许出现任何写操作工具
    forbidden = ("confirm", "transition", "upload", "delete", "update", "insert", "import", "run_eval")
    assert not any(any(f in n for f in forbidden) for n in names), names
    # 知识库客户端路径白名单断言：写接口与评测运行接口一律拒绝
    assert ZR_KB_CLIENT._request("POST", "/api/kb/documents", {})["code"] == 403
    assert ZR_KB_CLIENT._request("DELETE", "/api/kb/documents/1")["code"] == 403
    assert ZR_KB_CLIENT._request("POST", "/api/kb/eval/run", {})["code"] == 403

    ping = zr_handle_message({"jsonrpc": "2.0", "id": 3, "method": "ping", "params": {}})
    assert ping["result"] == {}

    unknown = zr_handle_message({"jsonrpc": "2.0", "id": 4, "method": "nope", "params": {}})
    assert unknown["error"]["code"] == ZR_ERR_METHOD

    bad_params = zr_handle_message({
        "jsonrpc": "2.0", "id": 5, "method": "tools/call",
        "params": {"name": "preview_nl_query", "arguments": {}},
    })
    assert bad_params["result"]["isError"] is True

    print("[selftest] OK | protocol=" + ZR_PROTOCOL_VERSION + " | tools=" + ",".join(names))
    print("[selftest] 只读性断言通过：未暴露任何写操作工具")


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        zr_selftest()
    else:
        zr_serve_stdio()
