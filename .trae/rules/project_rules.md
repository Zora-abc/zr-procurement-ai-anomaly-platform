# 项目开发规范（TRAE Rules）

## 项目概述
采购商品数据智能分析与异常跟进平台。核心链路：Excel/CSV 导入解析入库 → 自然语言问数（只读 SQL + ECharts 图表）→ 异常台账分类与状态流转 → Excel/PDF 报表导出。

## 技术栈
- 后端：Spring Boot 3.2、MyBatis-Plus 3.5、Spring Security、JWT、EasyExcel、JSqlParser、iText 8、MySQL 8.0
- 前端：Vue 3、Vite、Element Plus、ECharts、Pinia、Vue Router
- AI：OpenAI 兼容协议（DeepSeek / 通义千问 / Ollama / Mock 可插拔）
- 工具链：Python 标准库脚本（样例数据、模拟服务、MCP Server）

## 代码规范
- 后端分层：controller → service → mapper；controller 只做校验与响应包装。
- 统一响应体：`code / message / data / timestamp`；入参 DTO、出参 VO。
- 多表写入使用 `@Transactional`；前端使用组合式 API 与 `<script setup>`。
- 注释与用户可见文案保持简洁专业。

## 安全约束（强制）
1. AI 生成 SQL 只允许单条只读 SELECT，严禁任何写操作。
2. SQL 安全护栏五重校验不可绕过：只读关键字 → AST 语义判定 → 表白名单 → 强制 LIMIT → EXPLAIN 预检；校验前剥离字符串字面量防误杀。
3. 问数必须先 preview 后 confirm，previewToken 与已校验 SQL 绑定，确认时二次校验。
4. 问数数据源为独立只读账号，与业务主库隔离。
5. 所有凭据经环境变量注入，禁止写入源码、配置、日志或版本库。
6. MCP 工具集保持只读，不暴露导入、流转、上传、删除、运行评测等写接口；知识库侧 POST 路径需在只读白名单内。

## 本地验证
```bash
cd backend && mvn test
cd frontend && npm run build
python mcp-server/mcp_server.py --selftest
```
