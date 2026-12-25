#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
zr · 本地 OpenAI 兼容协议模拟服务（用于真实 HTTP 调用链路联调验证）
启动后把后端切到：
  ZR_AI_PROVIDER=deepseek DEEPSEEK_BASE_URL=http://localhost:8099/v1 DEEPSEEK_API_KEY=local-test
即可在不消耗真实 Token 的情况下，完整验证 ZrHttpLlmClient 的请求/解析/护栏/确认链路。

仅依赖 Python 标准库。
"""
import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

PORT = 8099


def generate_sql(question: str) -> dict:
    q = (question or "").strip().lower()
    if "模拟401" in q:
        return {"__status": 401, "__body": {"error": {"message": "Invalid API key"}}}
    if "模拟超时" in q:
        return {"__status": 500, "__body": {"error": {"message": "Simulated upstream error"}}}
    if any(k in q for k in ("删除", "修改", "清空", "插入", "drop", "delete", "update")):
        return {"sql": "DELETE FROM product WHERE category = '食品饮料'", "chartType": "table",
                "xAxis": "", "yAxis": "", "explanation": "模拟服务：检测到写操作意图，交给五重护栏拦截"}
    if any(k in q for k in ("失败次数", "失败较多", "失败排行", "操作失败")):
        return {"sql": "SELECT sku_code, name, COUNT(*) AS fail_cnt FROM product_op_log WHERE op_result = 'FAILED' GROUP BY sku_code, name ORDER BY fail_cnt DESC",
                "chartType": "bar", "xAxis": "name", "yAxis": "fail_cnt", "explanation": "模拟服务：按商品统计操作失败次数"}
    if any(k in q for k in ("本月", "异常记录汇总", "异常汇总")):
        return {"sql": "SELECT anomaly_type, severity, COUNT(*) AS cnt FROM anomaly_record WHERE DATE_FORMAT(create_time, '%Y-%m') = DATE_FORMAT(NOW(), '%Y-%m') GROUP BY anomaly_type, severity ORDER BY cnt DESC",
                "chartType": "bar", "xAxis": "anomaly_type", "yAxis": "cnt", "explanation": "模拟服务：本月异常记录汇总"}
    return {"sql": "SELECT category, COUNT(*) AS cnt FROM product WHERE deleted = 0 GROUP BY category ORDER BY cnt DESC",
            "chartType": "bar", "xAxis": "category", "yAxis": "cnt", "explanation": "模拟服务：各分类商品数量统计"}


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        sys.stdout.write("[zr-mock-llm] " + (fmt % args) + "\n")

    def do_POST(self):
        if self.path.rstrip("/") not in ("/v1/chat/completions", "/chat/completions"):
            self.send_error(404)
            return
        length = int(self.headers.get("Content-Length", "0"))
        payload = json.loads(self.rfile.read(length).decode("utf-8"))
        messages = payload.get("messages", [])
        user = next((m.get("content", "") for m in reversed(messages) if m.get("role") == "user"), "")
        sys.stdout.write(
            "[zr-mock-llm] model={} temperature={} json_mode={} auth={} question={}\n".format(
                payload.get("model"), payload.get("temperature"),
                payload.get("response_format", {}).get("type"),
                (self.headers.get("Authorization") or "")[:14] + "...",
                user[:80],
            )
        )
        sys.stdout.flush()

        result = generate_sql(user)
        status = result.pop("__status", 200)
        body = json.dumps(result, ensure_ascii=False)
        if status != 200:
            resp = json.dumps(result, ensure_ascii=False).encode("utf-8")
        else:
            resp = json.dumps({
                "id": "chatcmpl-zr-mock",
                "object": "chat.completion",
                "model": payload.get("model", "mock"),
                "choices": [{"index": 0, "finish_reason": "stop",
                             "message": {"role": "assistant", "content": body}}],
                "usage": {"prompt_tokens": 10, "completion_tokens": 20, "total_tokens": 30}
            }, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(resp)))
        self.end_headers()
        self.wfile.write(resp)

    def do_GET(self):
        if self.path.rstrip("/") in ("/health", "/v1/health"):
            resp = b'{"status":"ok","service":"zr-mock-openai-server"}'
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(resp)))
            self.end_headers()
            self.wfile.write(resp)
        else:
            self.send_error(404)


if __name__ == "__main__":
    print("zr mock OpenAI server listening on http://localhost:{}".format(PORT))
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
