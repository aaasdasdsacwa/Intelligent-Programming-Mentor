package com.tutor.smart.service;

import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathAdjustmentRecord;

import java.util.List;

/**
 * 路线动态调整服务（快照存证 / 掌握度驱动调整 / 进度重算 / 归档）
 */
public interface PathAdjustService {

    /**
     * 掌握度驱动调整：用户 active 路线中，对应知识点掌握度 >=70 的未完成节点标记已完成，
     * 记录 mastery_change 调整（before/after 快照）。无调整目标时静默跳过。
     */
    void adjustByMastery(Long userId);

    /**
     * 重算路线进度：completed 节点数 / 节点总数 × 100
     */
    void recalcProgress(Long pathId);

    /**
     * 归档路线并记 manual 调整记录（重新生成新路线时调用）
     */
    void archiveAndRecord(LearningPath path, String reason);

    /**
     * 查询某路线的调整记录（按时间倒序）
     */
    List<PathAdjustmentRecord> listByPath(Long pathId);
}
