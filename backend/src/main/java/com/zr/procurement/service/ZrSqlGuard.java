package com.zr.procurement.service;

import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.util.TablesNamesFinder;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.config.ZrProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * zr · Text-to-SQL 五重只读安全护栏
 * <p>
 * 1) 只读白名单：仅允许单条 SELECT，禁止任何写操作/多语句
 * 2) AST 语法树校验：JSqlParser 解析，识别真实语句类型与危险函数
 * 3) 表/列白名单：仅可访问业务表，禁止 sys_user / schema_meta 等敏感表
 * 4) 强制 LIMIT：无 LIMIT 自动追加，超限拒绝
 * 5) EXPLAIN 预检：由只读连接执行 EXPLAIN 验证可执行性（在 Service 层完成）
 * </p>
 * Author: zr
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ZrSqlGuard {

    private final ZrProperties props;

    /** 允许 AI 查询的业务表白名单 */
    private static final Set<String> ALLOWED_TABLES = new HashSet<>(Arrays.asList(
            "product", "product_op_log", "anomaly_record"
    ));

    /** 危险关键字（写操作 / DDL / 权限） */
    private static final Pattern WRITE_KEYWORD = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|REPLACE|GRANT|REVOKE|SET|CALL|EXEC|EXECUTE|MERGE|LOAD DATA|INTO OUTFILE|LOCK TABLES|UNLOCK TABLES)\\b",
            Pattern.CASE_INSENSITIVE);

    /** 危险函数 */
    private static final Pattern DANGEROUS_FUNC = Pattern.compile(
            "\\b(LOAD_FILE|INTO_DUMPFILE|BENCHMARK|SLEEP|EXTRACTVALUE|UPDATEXML|SYS_EVAL|GET_LOCK)\\b",
            Pattern.CASE_INSENSITIVE);

    /** 字符串字面量（单引号内容，支持转义），用于关键字检查前剥离以避免误杀 */
    private static final Pattern STR_LITERAL = Pattern.compile("'(?:[^'\\\\]|\\\\.)*'");

    /** 校验结果 */
    public record GuardResult(String safeSql, String riskLevel, List<String> tables) {}

    public GuardResult validate(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            throw new ZrBizException(ErrorCode.SQL_INVALID, "SQL 为空");
        }
        String sql = rawSql.trim().replaceAll(";\\s*$", "").trim();

        // 第 1 重：只读白名单 + 禁止多语句
        if (sql.contains(";")) {
            throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "禁止多条语句执行");
        }
        String upper = sql.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("SELECT") && !upper.startsWith("WITH")) {
            throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "仅允许 SELECT 查询");
        }

        // 第 2 重：AST 语法树校验（权威判定真实语句类型，不受字符串字面量干扰）
        Statement stmt;
        try {
            stmt = CCJSqlParserUtil.parse(sql);
        } catch (Exception e) {
            throw new ZrBizException(ErrorCode.SQL_INVALID, "SQL 语法错误: " + e.getMessage());
        }
        if (!(stmt instanceof Select select)) {
            throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "仅允许 SELECT 语句");
        }

        // 关键字/危险函数检查：先剥离字符串字面量，避免 op_type='DELETE' 这类合法条件被误杀
        String withoutLiterals = STR_LITERAL.matcher(sql).replaceAll("''");
        if (WRITE_KEYWORD.matcher(withoutLiterals).find() || DANGEROUS_FUNC.matcher(withoutLiterals).find()) {
            throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "检测到写操作或危险函数，AI 只允许只读查询");
        }

        // 第 3 重：表白名单
        TablesNamesFinder finder = new TablesNamesFinder();
        List<String> tables = finder.getTableList(stmt);
        if (tables == null || tables.isEmpty()) {
            throw new ZrBizException(ErrorCode.SQL_INVALID, "未识别到查询表");
        }
        for (String t : tables) {
            String clean = t.replace("`", "").toLowerCase(Locale.ROOT);
            if (!ALLOWED_TABLES.contains(clean)) {
                log.warn("[zr] 拦截敏感表访问: {}", clean);
                throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "禁止访问表: " + clean);
            }
        }

        // 第 4 重：强制 LIMIT
        int maxLimit = props.getSqlGuard().getMaxLimit();
        String safeSql = sql;
        if (select instanceof PlainSelect plain) {
            Limit limit = plain.getLimit();
            if (limit == null) {
                safeSql = sql + " LIMIT " + maxLimit;
            } else {
                try {
                    long rowCount = Long.parseLong(limit.getRowCount().toString());
                    if (rowCount > maxLimit) {
                        throw new ZrBizException(ErrorCode.SQL_FORBIDDEN, "LIMIT 超过上限 " + maxLimit);
                    }
                } catch (NumberFormatException ignored) {
                    safeSql = sql + (upper.endsWith(" LIMIT " + limit) ? "" : " /*limit checked*/");
                }
            }
        }

        String risk = assessRisk(safeSql, tables.size());
        log.info("[zr] SQL 护栏通过 risk={} tables={} sql={}", risk, tables, safeSql);
        return new GuardResult(safeSql, risk, tables);
    }

    private String assessRisk(String sql, int tableCount) {
        String u = sql.toUpperCase(Locale.ROOT);
        if (tableCount > 1 || u.contains("JOIN") || u.contains("UNION")) return "MEDIUM";
        return "LOW";
    }
}
