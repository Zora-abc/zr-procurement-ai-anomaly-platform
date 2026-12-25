package com.zr.procurement.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zr.procurement.common.ErrorCode;
import com.zr.procurement.common.ZrBizException;
import com.zr.procurement.dto.AnomalyQueryDTO;
import com.zr.procurement.dto.AnomalyTransitionDTO;
import com.zr.procurement.entity.AnomalyRecord;
import com.zr.procurement.entity.AnomalyStatusLog;
import com.zr.procurement.mapper.AnomalyRecordMapper;
import com.zr.procurement.mapper.AnomalyStatusLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * zr · 异常台账与状态机服务
 * 状态机：PENDING -> PROCESSING -> RESOLVED / IGNORED；PENDING 可直接 IGNORED
 */
@Service
@RequiredArgsConstructor
public class ZrAnomalyService {

    private final AnomalyRecordMapper anomalyMapper;
    private final AnomalyStatusLogMapper statusLogMapper;

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "PENDING", Set.of("PROCESSING", "RESOLVED", "IGNORED"),
            "PROCESSING", Set.of("RESOLVED", "IGNORED"),
            "RESOLVED", Set.of(),
            "IGNORED", Set.of()
    );

    public IPage<AnomalyRecord> list(AnomalyQueryDTO q) {
        Page<AnomalyRecord> page = new Page<>(q.getCurrent() == null ? 1 : q.getCurrent(),
                q.getSize() == null ? 10 : q.getSize());
        LocalDateTime start = parseStart(q.getStartDate());
        LocalDateTime end = parseEnd(q.getEndDate());
        return anomalyMapper.selectPage(page, Wrappers.<AnomalyRecord>lambdaQuery()
                .eq(notBlank(q.getAnomalyType()), AnomalyRecord::getAnomalyType, q.getAnomalyType())
                .eq(notBlank(q.getSeverity()), AnomalyRecord::getSeverity, q.getSeverity())
                .eq(notBlank(q.getStatus()), AnomalyRecord::getStatus, q.getStatus())
                .eq(notBlank(q.getCategory()), AnomalyRecord::getCategory, q.getCategory())
                .and(notBlank(q.getKeyword()), w -> w
                        .like(AnomalyRecord::getSkuCode, q.getKeyword())
                        .or().like(AnomalyRecord::getName, q.getKeyword())
                        .or().like(AnomalyRecord::getAnomalyNo, q.getKeyword()))
                .ge(start != null, AnomalyRecord::getCreateTime, start)
                .le(end != null, AnomalyRecord::getCreateTime, end)
                .orderByDesc(AnomalyRecord::getCreateTime));
    }

    private LocalDateTime parseStart(String s) {
        if (!notBlank(s)) return null;
        return LocalDateTime.parse(s.length() == 10 ? s + " 00:00:00" : s);
    }
    private LocalDateTime parseEnd(String s) {
        if (!notBlank(s)) return null;
        return LocalDateTime.parse(s.length() == 10 ? s + " 23:59:59" : s);
    }

    public List<AnomalyRecord> listForExport(AnomalyQueryDTO q) {
        return anomalyMapper.selectList(Wrappers.<AnomalyRecord>lambdaQuery()
                .eq(notBlank(q.getAnomalyType()), AnomalyRecord::getAnomalyType, q.getAnomalyType())
                .eq(notBlank(q.getSeverity()), AnomalyRecord::getSeverity, q.getSeverity())
                .eq(notBlank(q.getStatus()), AnomalyRecord::getStatus, q.getStatus())
                .eq(notBlank(q.getCategory()), AnomalyRecord::getCategory, q.getCategory())
                .and(notBlank(q.getKeyword()), w -> w
                        .like(AnomalyRecord::getSkuCode, q.getKeyword())
                        .or().like(AnomalyRecord::getName, q.getKeyword()))
                .orderByDesc(AnomalyRecord::getCreateTime)
                .last("LIMIT 10000"));
    }

    public Map<String, Object> detail(Long id) {
        AnomalyRecord a = anomalyMapper.selectById(id);
        if (a == null) throw new ZrBizException(ErrorCode.NOT_FOUND, "异常记录不存在");
        List<AnomalyStatusLog> logs = statusLogMapper.selectList(
                Wrappers.<AnomalyStatusLog>lambdaQuery().eq(AnomalyStatusLog::getAnomalyId, id)
                        .orderByAsc(AnomalyStatusLog::getCreateTime));
        return Map.of("record", a, "timeline", logs);
    }

    @Transactional(rollbackFor = Exception.class)
    public AnomalyRecord transition(Long id, AnomalyTransitionDTO dto, String operator) {
        AnomalyRecord a = anomalyMapper.selectById(id);
        if (a == null) throw new ZrBizException(ErrorCode.NOT_FOUND, "异常记录不存在");
        String to = dto.getToStatus().toUpperCase();
        Set<String> allowed = TRANSITIONS.getOrDefault(a.getStatus(), Set.of());
        if (!allowed.contains(to)) {
            throw new ZrBizException(ErrorCode.ANOMALY_STATUS_INVALID,
                    a.getStatus() + " -> " + to + " 不允许");
        }
        String from = a.getStatus();
        a.setStatus(to);
        a.setHandler(dto.getHandler() == null || dto.getHandler().isBlank() ? operator : dto.getHandler());
        a.setHandleNote(dto.getNote());
        a.setHandleTime(LocalDateTime.now());
        // 乐观锁：version 不匹配时更新 0 行
        int rows = anomalyMapper.updateById(a);
        if (rows == 0) {
            throw new ZrBizException(ErrorCode.ANOMALY_STATUS_INVALID, "并发修改冲突，请刷新后重试");
        }
        AnomalyStatusLog sl = new AnomalyStatusLog();
        sl.setAnomalyId(a.getId());
        sl.setAnomalyNo(a.getAnomalyNo());
        sl.setFromStatus(from);
        sl.setToStatus(to);
        sl.setOperator(a.getHandler());
        sl.setNote(dto.getNote());
        statusLogMapper.insert(sl);
        return anomalyMapper.selectById(id);
    }

    private boolean notBlank(String s) { return s != null && !s.isBlank(); }
}
