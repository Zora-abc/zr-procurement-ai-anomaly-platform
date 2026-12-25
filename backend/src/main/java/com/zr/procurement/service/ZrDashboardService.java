package com.zr.procurement.service;

import com.zr.procurement.vo.DashboardVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * zr · 驾驶舱统计服务
 */
@Service
@RequiredArgsConstructor
public class ZrDashboardService {

    @Qualifier("readOnlyJdbcTemplate")
    private final JdbcTemplate jdbc;

    public DashboardVO overview() {
        DashboardVO vo = new DashboardVO();
        vo.setProductCount(count("SELECT COUNT(*) FROM product WHERE deleted = 0"));
        vo.setOpLogCount(count("SELECT COUNT(*) FROM product_op_log"));
        vo.setAnomalyTotal(count("SELECT COUNT(*) FROM anomaly_record"));
        vo.setAnomalyPending(count("SELECT COUNT(*) FROM anomaly_record WHERE status = 'PENDING'"));
        vo.setAnomalyProcessing(count("SELECT COUNT(*) FROM anomaly_record WHERE status = 'PROCESSING'"));
        vo.setAnomalyResolved(count("SELECT COUNT(*) FROM anomaly_record WHERE status = 'RESOLVED'"));
        long total = vo.getAnomalyTotal();
        vo.setResolveRate(total == 0 ? 0 : Math.round(vo.getAnomalyResolved() * 1000.0 / total) / 10.0);

        vo.setCategoryDistribution(q("SELECT category AS name, COUNT(*) AS value FROM product WHERE deleted=0 GROUP BY category ORDER BY value DESC"));
        vo.setAnomalyByType(q("SELECT anomaly_type AS name, COUNT(*) AS value FROM anomaly_record GROUP BY anomaly_type ORDER BY value DESC"));
        vo.setAnomalyTrend(q("SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS name, COUNT(*) AS value FROM anomaly_record WHERE create_time >= DATE_SUB(NOW(), INTERVAL 30 DAY) GROUP BY DATE_FORMAT(create_time, '%Y-%m-%d') ORDER BY name"));
        vo.setTopFailedProducts(q("SELECT name AS name, COUNT(*) AS value FROM product_op_log WHERE op_result='FAILED' GROUP BY sku_code, name ORDER BY value DESC LIMIT 8"));
        vo.setRecentBatches(q("SELECT batch_no AS batchNo, file_name AS fileName, total_rows AS totalRows, success_rows AS successRows, fail_rows AS failRows, create_time AS createTime FROM import_batch ORDER BY create_time DESC LIMIT 6"));
        return vo;
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }

    private List<Map<String, Object>> q(String sql) {
        return jdbc.queryForList(sql);
    }
}
