package com.tutor.smart.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.PathAdjustmentRecordMapper;
import com.tutor.smart.mapper.PathNodeMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.PathAdjustmentRecord;
import com.tutor.smart.model.entity.PathNode;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.service.PathAdjustService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 路线动态调整服务实现类
 * 只依赖 Mapper（不注入业务 Service），供 LearningPath/Judge/Assessment 多方复用，避免循环依赖
 */
@Service
@Slf4j
public class PathAdjustServiceImpl extends ServiceImpl<PathAdjustmentRecordMapper, PathAdjustmentRecord> implements PathAdjustService {

    /** 掌握度达标阈值（与 MasteryService 的 L3 一致） */
    private static final int MASTERED_THRESHOLD = 70;

    @Autowired
    private LearningPathMapper learningPathMapper;

    @Autowired
    private PathNodeMapper pathNodeMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjustByMastery(Long userId) {
        List<LearningPath> activePaths = learningPathMapper.selectList(new QueryWrapper<LearningPath>()
                .eq("user_id", userId).eq("status", "active"));
        if (activePaths.isEmpty()) {
            return;
        }
        for (LearningPath path : activePaths) {
            // 仅未完成且已挂知识点的节点参与调整
            List<PathNode> nodes = pathNodeMapper.selectList(new QueryWrapper<PathNode>()
                    .eq("path_id", path.getId()).ne("status", 2).isNotNull("knowledge_point_id")
                    .orderByAsc("sequence"));
            if (nodes.isEmpty()) {
                continue;
            }
            List<Long> pointIds = nodes.stream().map(PathNode::getKnowledgePointId).distinct().toList();
            Map<Long, UserKnowledgeMastery> masteryMap = masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                            .eq("user_id", userId).in("knowledge_point_id", pointIds))
                    .stream().collect(Collectors.toMap(UserKnowledgeMastery::getKnowledgePointId, m -> m, (a, b) -> a));

            List<PathNode> targets = nodes.stream()
                    .filter(n -> {
                        UserKnowledgeMastery m = masteryMap.get(n.getKnowledgePointId());
                        return m != null && m.getMasteryLevel() != null && m.getMasteryLevel() >= MASTERED_THRESHOLD;
                    })
                    .toList();
            if (targets.isEmpty()) {
                continue;
            }

            String before = snapshotNodes(path.getId());
            for (PathNode target : targets) {
                target.setStatus(2);
                pathNodeMapper.updateById(target);
            }
            recalcProgress(path.getId());
            String after = snapshotNodes(path.getId());

            String names = targets.stream().map(PathNode::getNodeName).collect(Collectors.joining("、"));
            insertAdjustment(path.getId(), "mastery_change", "system",
                    "知识点掌握度达到 " + MASTERED_THRESHOLD + " 分，自动完成节点：" + names, before, after);
        }
    }

    @Override
    public void recalcProgress(Long pathId) {
        try {
            Long total = pathNodeMapper.selectCount(new QueryWrapper<PathNode>().eq("path_id", pathId));
            if (total == null || total == 0) {
                return;
            }
            Long completed = pathNodeMapper.selectCount(new QueryWrapper<PathNode>()
                    .eq("path_id", pathId).eq("status", 2));
            int progress = (int) Math.round(100.0 * completed / total);
            LearningPath path = learningPathMapper.selectById(pathId);
            if (path != null) {
                path.setProgress(progress);
                learningPathMapper.updateById(path);
            }
        } catch (Exception e) {
            log.error("路线进度重算失败, pathId: {}", pathId, e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void archiveAndRecord(LearningPath path, String reason) {
        insertAdjustment(path.getId(), "manual", "user", reason, snapshotNodes(path.getId()), "[]");
        path.setStatus("archived");
        learningPathMapper.updateById(path);
    }

    @Override
    public List<PathAdjustmentRecord> listByPath(Long pathId) {
        return baseMapper.selectList(new QueryWrapper<PathAdjustmentRecord>()
                .eq("path_id", pathId).orderByDesc("create_time").orderByDesc("id"));
    }

    private void insertAdjustment(Long pathId, String reasonType, String triggerBy,
                                  String reason, String before, String after) {
        PathAdjustmentRecord record = new PathAdjustmentRecord();
        record.setPathId(pathId);
        record.setReasonType(reasonType);
        record.setTriggerBy(triggerBy);
        record.setReason(reason);
        record.setBeforeSnapshot(before);
        record.setAfterSnapshot(after);
        baseMapper.insert(record);
    }

    /**
     * 节点快照：{ "nodes": [ {nodeId, name, sequence, status, pointId} ] }
     */
    private String snapshotNodes(Long pathId) {
        List<PathNode> nodes = pathNodeMapper.selectList(new QueryWrapper<PathNode>()
                .eq("path_id", pathId).orderByAsc("sequence"));
        List<Map<String, Object>> items = new ArrayList<>();
        for (PathNode node : nodes) {
            Map<String, Object> item = new HashMap<>();
            item.put("nodeId", node.getId());
            item.put("name", node.getNodeName());
            item.put("sequence", node.getSequence());
            item.put("status", node.getStatus());
            item.put("pointId", node.getKnowledgePointId());
            items.add(item);
        }
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("nodes", items);
        return JSONUtil.toJsonStr(snapshot);
    }
}
