package com.zr.procurement.vo;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class DashboardVO {
    private long productCount;
    private long opLogCount;
    private long anomalyTotal;
    private long anomalyPending;
    private long anomalyProcessing;
    private long anomalyResolved;
    private double resolveRate;
    private List<Map<String, Object>> categoryDistribution;
    private List<Map<String, Object>> anomalyByType;
    private List<Map<String, Object>> anomalyTrend;
    private List<Map<String, Object>> topFailedProducts;
    private List<Map<String, Object>> recentBatches;
}
