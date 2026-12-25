package com.zr.procurement.service.impl;

/**
 * zr · 本地规则引擎（无 Spring 依赖）
 * 用途：① mock 模式主引擎；② 真实大模型调用失败且开启 fallback-to-mock 时的降级引擎。
 * 对写操作意图刻意生成危险 SQL，用于触发五重护栏拦截。
 */
public final class ZrMockRuleEngine {

    private ZrMockRuleEngine() {}

    public static String generate(String userPrompt) {
        String q = userPrompt == null ? "" : userPrompt.trim();

        // 对写操作意图，生成危险 SQL 以触发五重护栏拦截
        if (containsAny(q, "删除", "修改", "清空", "插入", "新增一条", "drop", "delete", "update", "remove")) {
            return json("DELETE FROM product WHERE category = '食品饮料'", "table", "", "",
                    "检测到写操作意图，此语句将被安全护栏拦截，AI 不允许直接执行写操作");
        }
        if (containsAny(q, "失败次数", "失败较多", "失败最多", "失败排行", "操作失败", "失败商品")) {
            return json("SELECT sku_code, name, COUNT(*) AS fail_cnt FROM product_op_log WHERE op_result = 'FAILED' GROUP BY sku_code, name ORDER BY fail_cnt DESC",
                    "bar", "name", "fail_cnt", "按商品统计操作失败次数，降序排列");
        }
        if (containsAny(q, "本月", "异常记录汇总", "异常汇总", "异常统计", "异常分布")) {
            return json("SELECT anomaly_type, severity, COUNT(*) AS cnt FROM anomaly_record WHERE DATE_FORMAT(create_time, '%Y-%m') = DATE_FORMAT(NOW(), '%Y-%m') GROUP BY anomaly_type, severity ORDER BY cnt DESC",
                    "bar", "anomaly_type", "cnt", "本月异常记录按类型与等级汇总");
        }
        if (containsAny(q, "失败原因", "原因分布", "原因统计")) {
            return json("SELECT fail_reason, COUNT(*) AS cnt FROM product_op_log WHERE op_result = 'FAILED' GROUP BY fail_reason ORDER BY cnt DESC",
                    "pie", "fail_reason", "cnt", "操作失败原因分布");
        }
        if (containsAny(q, "状态", "待处理", "处理中", "已解决")) {
            return json("SELECT status, COUNT(*) AS cnt FROM anomaly_record GROUP BY status ORDER BY cnt DESC",
                    "pie", "status", "cnt", "异常台账状态分布");
        }
        if (containsAny(q, "库存")) {
            return json("SELECT category, SUM(stock) AS total_stock FROM product WHERE deleted = 0 GROUP BY category ORDER BY total_stock DESC",
                    "bar", "category", "total_stock", "各分类商品库存总量");
        }
        if (containsAny(q, "分类", "类别", "数量", "各分类")) {
            return json("SELECT category, COUNT(*) AS cnt FROM product WHERE deleted = 0 GROUP BY category ORDER BY cnt DESC",
                    "bar", "category", "cnt", "按商品分类统计商品数量");
        }
        if (containsAny(q, "采购价", "价格", "均价")) {
            return json("SELECT category, ROUND(AVG(purchase_price), 2) AS avg_price FROM product WHERE deleted = 0 GROUP BY category ORDER BY avg_price DESC",
                    "bar", "category", "avg_price", "各分类平均采购价");
        }
        // 默认兜底
        return json("SELECT category, COUNT(*) AS cnt FROM product WHERE deleted = 0 GROUP BY category ORDER BY cnt DESC",
                "table", "category", "cnt", "默认展示各分类商品数量统计");
    }

    private static boolean containsAny(String text, String... keys) {
        String lower = text.toLowerCase();
        for (String k : keys) {
            if (lower.contains(k.toLowerCase())) return true;
        }
        return false;
    }

    private static String json(String sql, String chart, String x, String y, String explain) {
        return "{\"sql\":\"" + sql.replace("\"", "\\\"") + "\",\"chartType\":\"" + chart
                + "\",\"xAxis\":\"" + x + "\",\"yAxis\":\"" + y
                + "\",\"explanation\":\"" + explain + "\"}";
    }
}
