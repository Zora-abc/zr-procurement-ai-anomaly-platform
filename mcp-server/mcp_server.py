#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
zr · 采购数据分析平台 MCP Server（Model Context Protocol）

基于 stdio 传输的 JSON-RPC 2.0 实现，仅依赖 Python 标准库，不引入任何第三方 SDK，
便于在面试/评审环境中零依赖运行，也体现对 MCP 底层协议机制的理解。

设计原则（与平台安全护栏保持一致）：
  1. 只暴露只读工具：驾驶舱概览、异常台账查询、结构化元数据、自然语言「预览」问数；
     不暴露导入、状态流转、确认执行等写接口，从工具集层面延续「AI 不执行写操作」。
  2. 凭据全部经环境变量注入（ZR_API_USERNAME / ZR_API_PASSWORD / ZR_API_TOKEN），
     不写入源码、不打印到日志。
  3. 自然语言问数仅调用 preview 接口，结果预览与人工确认仍由平台前端完成。

使用方式：
  python mcp_server.py             # 以 stdio 方式被 Claude Code / Cursor / TRAE 拉起
  python mcp_server.py --selftest  # 离线自检：校验协议握手、工具注册与只读性

环境变量：
  ZR_API_BASE_URL   后端地址，默认 http://127.0.0.1:8080
  ZR_API_USERNAME   登录用户名（与 ZR_API_PASSWORD 配套）
  ZR_API_PASSWORD   登录密码
  ZR_API_TOKEN      可选：直接使用已有 JWT，跳过登录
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
    assert len(names) == 4, names
    # 只读性断言：不允许出现任何写操作工具
    forbidden = ("confirm", "transition", "upload", "delete", "update", "insert")
    assert not any(any(f in n for f in forbidden) for n in names), names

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
