#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
zr · MCP 客户端端到端冒烟测试

以真实 MCP 客户端的方式拉起 mcp_server.py 子进程，通过双向 stdio 走完
initialize → notifications/initialized → tools/list → tools/call 完整生命周期，
并连真实后端的 9 个只读工具（采购平台 4 个 + 知识库 5 个）。凭据从环境变量读取，脚本不打印任何凭据。

运行：
  set ZR_API_USERNAME=<用户名> && set ZR_API_PASSWORD=<密码>
  python mcp-server/smoke_test.py
"""
import json
import os
import subprocess
import sys

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

SERVER = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mcp_server.py")


class ZrMcpClient:
    def __init__(self):
        env = os.environ.copy()
        self._proc = subprocess.Popen(
            [sys.executable, SERVER],
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            env=env,
            text=True,
            encoding="utf-8",
        )
        self._seq = 0

    def _send(self, msg):
        self._proc.stdin.write(json.dumps(msg, ensure_ascii=False) + "\n")
        self._proc.stdin.flush()

    def _recv(self):
        line = self._proc.stdout.readline()
        if not line:
            raise RuntimeError("server 提前退出: " + self._proc.stderr.read())
        return json.loads(line)

    def call(self, method, params=None, notify=False):
        self._seq += 1
        msg = {"jsonrpc": "2.0", "method": method, "params": params or {}}
        if not notify:
            msg["id"] = self._seq
        self._send(msg)
        return None if notify else self._recv()

    def close(self):
        self._proc.stdin.close()
        self._proc.terminate()
        try:
            self._proc.wait(timeout=3)
        except Exception:
            self._proc.kill()


def main():
    client = ZrMcpClient()
    try:
        init = client.call("initialize", {
            "protocolVersion": "2024-11-05",
            "capabilities": {},
            "clientInfo": {"name": "smoke-test", "version": "1.0.0"},
        })
        assert init["result"]["protocolVersion"] == "2024-11-05"
        print("[1/4] initialize OK -> " + init["result"]["serverInfo"]["name"])

        client.call("notifications/initialized", notify=True)

        tools = client.call("tools/list")["result"]["tools"]
        print("[2/4] tools/list OK -> " + ", ".join(t["name"] for t in tools))

        cases = [
            ("get_dashboard_overview", {}),
            ("list_anomaly_records", {"status": "PENDING", "size": 3}),
            ("get_schema_meta", {}),
            ("preview_nl_query", {"question": "按分类统计商品数量"}),
            ("get_kb_stats", {}),
            ("list_kb_documents", {"page": 1, "size": 3}),
            ("search_kb_chunks", {"question": "单笔采购金额超过多少需要分管副总审批？"}),
            ("ask_kb_question", {"question": "单笔采购金额超过多少需要分管副总审批？"}),
            ("list_kb_eval_runs", {"page": 1, "size": 3}),
        ]
        for i, (name, args) in enumerate(cases, start=1):
            res = client.call("tools/call", {"name": name, "arguments": args})["result"]
            assert res["isError"] is False, "工具报错: " + name + " -> " + str(res)
            text = res["content"][0]["text"]
            parsed = json.loads(text)
            # 成功时服务端解包 ZrResult，content 直接是 data；失败时 isError=True
            assert isinstance(parsed, (dict, list)) and parsed, "工具返回空数据: " + name
            preview = text.replace("\n", " ")[:110]
            print("  [{}] tools/call {} OK -> {}".format(i, name, preview))

        print("[4/4] 全部 {} 个只读工具端到端跑通（真实后端 + 子进程 stdio）".format(len(cases)))
    finally:
        client.close()


if __name__ == "__main__":
    main()
