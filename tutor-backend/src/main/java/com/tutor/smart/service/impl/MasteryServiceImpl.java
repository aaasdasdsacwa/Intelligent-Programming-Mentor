package com.tutor.smart.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.mapper.AssessmentRecordMapper;
import com.tutor.smart.mapper.KnowledgeCategoryMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.LearningRecordMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.model.dto.AssessmentAnswerItem;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.entity.AssessmentRecord;
import com.tutor.smart.model.entity.KnowledgeCategory;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.LearningRecord;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.enums.AssessmentLanguage;
import com.tutor.smart.model.vo.MasteryOverviewVO;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.PathAdjustService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 知识点掌握度服务实现类
 * 本阶段：由测评答题明细按知识点折算（覆盖语义）；阶段5起行为增量重算
 */
@Service
@Slf4j
public class MasteryServiceImpl extends ServiceImpl<UserKnowledgeMasteryMapper, UserKnowledgeMastery> implements MasteryService {

    /** 难度权重（与 AssessmentServiceImpl 同款规则） */
    private static final Map<String, Integer> DIFFICULTY_WEIGHT = Map.of("easy", 1, "medium", 2, "hard", 3);

    /** 简答折算按 medium 档权重 */
    private static final int SHORT_ANSWER_WEIGHT = 2;

    /** 简答判对阈值（与 AssessmentServiceImpl.grade 一致） */
    private static final int SHORT_ANSWER_PASS_SCORE = 60;

    @Autowired
    private AssessmentQuestionMapper questionMapper;

    @Autowired
    private AssessmentRecordMapper recordMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private KnowledgeCategoryMapper categoryMapper;

    @Autowired
    private LearningRecordMapper learningRecordMapper;

    @Autowired
    private PathAdjustService pathAdjustService;

    /** 行为重算窗口（天） */
    private static final int BEHAVIOR_WINDOW_DAYS = 30;

    /** 样本量饱和上限：10 次行为即视为充分样本 */
    private static final int VOLUME_SATURATION = 10;

    /** EMA 平滑系数：单次重算最多向行为正确率方向移动 50% 差距 */
    private static final double EMA_FACTOR = 0.5;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MasteryOverviewVO getOverview(Long userId) {
        MasteryOverviewVO vo = new MasteryOverviewVO();
        QueryWrapper<UserKnowledgeMastery> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);

        if (baseMapper.selectCount(wrapper) == 0) {
            // 懒迁移：老用户（阶段3上线前完成过测评）由最近一次已完成记录推导
            migrateFromLatestRecord(userId);
        }

        QueryWrapper<AssessmentRecord> recordWrapper = new QueryWrapper<>();
        recordWrapper.eq("user_id", userId).eq("status", 1).orderByDesc("id").last("LIMIT 1");
        AssessmentRecord latest = recordMapper.selectOne(recordWrapper);
        vo.setHasAssessment(latest != null);
        vo.setLatestAssessmentLanguage(latest == null ? null : latest.getLanguage());

        List<UserKnowledgeMastery> rows = baseMapper.selectList(wrapper);
        if (rows.isEmpty()) {
            return vo;
        }

        // 装配：掌握度行 → 知识点 → 主题分类 → 语言分类（主题分类与其父分类一起批量查询）
        List<Long> pointIds = rows.stream().map(UserKnowledgeMastery::getKnowledgePointId).distinct().toList();
        Map<Long, KnowledgePoint> pointMap = pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
        List<Long> themeCategoryIds = pointMap.values().stream().map(KnowledgePoint::getCategoryId).distinct().toList();
        Map<Long, KnowledgeCategory> categoryMap = new HashMap<>(categoryMapper.selectBatchIds(themeCategoryIds).stream()
                .collect(Collectors.toMap(KnowledgeCategory::getId, Function.identity(), (a, b) -> a)));
        List<Long> languageCategoryIds = categoryMap.values().stream().map(KnowledgeCategory::getParentId)
                .filter(id -> id != null).distinct().toList();
        if (!languageCategoryIds.isEmpty()) {
            categoryMap.putAll(categoryMapper.selectBatchIds(languageCategoryIds).stream()
                    .collect(Collectors.toMap(KnowledgeCategory::getId, Function.identity(), (a, b) -> a)));
        }

        // 语言节点（categoryId → LanguageMasteryVO）
        Map<Long, MasteryOverviewVO.LanguageMasteryVO> langMap = new HashMap<>();
        // 主题节点（categoryId → ThemeMasteryVO）
        Map<Long, MasteryOverviewVO.ThemeMasteryVO> themeMap = new HashMap<>();

        for (UserKnowledgeMastery row : rows) {
            KnowledgePoint point = pointMap.get(row.getKnowledgePointId());
            if (point == null) {
                continue;
            }
            KnowledgeCategory themeCat = categoryMap.get(point.getCategoryId());
            if (themeCat == null || themeCat.getParentId() == null) {
                continue;
            }
            KnowledgeCategory langCat = categoryMap.get(themeCat.getParentId());
            if (langCat == null) {
                continue;
            }
            MasteryOverviewVO.LanguageMasteryVO langVO = langMap.computeIfAbsent(langCat.getId(), k -> {
                MasteryOverviewVO.LanguageMasteryVO l = new MasteryOverviewVO.LanguageMasteryVO();
                l.setTag(languageTagOf(langCat.getName()));
                l.setName(langCat.getName());
                return l;
            });
            MasteryOverviewVO.ThemeMasteryVO themeVO = themeMap.computeIfAbsent(themeCat.getId(), k -> {
                MasteryOverviewVO.ThemeMasteryVO t = new MasteryOverviewVO.ThemeMasteryVO();
                t.setCategoryId(themeCat.getId());
                t.setCategoryName(themeCat.getName());
                langVO.getThemes().add(t);
                return t;
            });
            MasteryOverviewVO.PointMasteryVO pv = new MasteryOverviewVO.PointMasteryVO();
            pv.setPointId(point.getId());
            pv.setTag(point.getTag());
            pv.setName(point.getName());
            pv.setMasteryLevel(row.getMasteryLevel());
            pv.setLevel(levelOf(row.getMasteryLevel()));
            pv.setCorrectCount(row.getCorrectCount());
            pv.setWrongCount(row.getWrongCount());
            pv.setLastPracticeTime(row.getLastPracticeTime());
            themeVO.getPoints().add(pv);
        }

        // 排序 + 主题统计
        List<MasteryOverviewVO.LanguageMasteryVO> languages = new ArrayList<>(langMap.values());
        for (MasteryOverviewVO.LanguageMasteryVO langVO : languages) {
            for (MasteryOverviewVO.ThemeMasteryVO themeVO : langVO.getThemes()) {
                int sum = themeVO.getPoints().stream().mapToInt(MasteryOverviewVO.PointMasteryVO::getMasteryLevel).sum();
                int mastered = (int) themeVO.getPoints().stream()
                        .filter(p -> p.getMasteryLevel() != null && p.getMasteryLevel() >= 70).count();
                themeVO.setPointCount(themeVO.getPoints().size());
                themeVO.setAvgMastery(themeVO.getPoints().isEmpty() ? 0 : sum / themeVO.getPoints().size());
                themeVO.setMasteredCount(mastered);
                themeVO.getPoints().sort(Comparator.comparingInt(p -> pointMap.get(p.getPointId()).getSort() == null
                        ? 0 : pointMap.get(p.getPointId()).getSort()));
            }
            langVO.getThemes().sort(Comparator.comparingInt(t -> {
                KnowledgeCategory c = categoryMap.get(t.getCategoryId());
                return c == null || c.getSort() == null ? 0 : c.getSort();
            }));
        }
        languages.sort(Comparator.comparingInt(l -> languageSortOf(l.getName())));
        vo.setLanguages(languages);
        return vo;
    }

    @Override
    public void writeFromAssessment(Long userId, List<AssessmentAnswerItem> answers) {
        if (userId == null || answers == null || answers.isEmpty()) {
            return;
        }
        List<Long> qids = answers.stream().map(AssessmentAnswerItem::getQid).filter(id -> id != null).distinct().toList();
        if (qids.isEmpty()) {
            return;
        }
        Map<Long, AssessmentQuestion> questionMap = questionMapper.selectBatchIds(qids).stream()
                .collect(Collectors.toMap(AssessmentQuestion::getId, Function.identity(), (a, b) -> a));

        // 按知识点聚合加权得分与对错次数
        Map<Long, PointAggregation> aggMap = new HashMap<>();
        int skipped = 0;
        for (AssessmentAnswerItem a : answers) {
            AssessmentQuestion q = questionMap.get(a.getQid());
            if (q == null || q.getKnowledgePointId() == null) {
                skipped++;
                continue;
            }
            PointAggregation agg = aggMap.computeIfAbsent(q.getKnowledgePointId(), k -> new PointAggregation());
            if ("short_answer".equals(a.getType())) {
                int score = a.getScore() == null ? 0 : a.getScore();
                agg.earned += (score / 100.0) * SHORT_ANSWER_WEIGHT;
                agg.total += SHORT_ANSWER_WEIGHT;
                if (score >= SHORT_ANSWER_PASS_SCORE) {
                    agg.correct++;
                } else {
                    agg.wrong++;
                }
            } else {
                int weight = DIFFICULTY_WEIGHT.getOrDefault(a.getDifficulty(), SHORT_ANSWER_WEIGHT);
                if (Boolean.TRUE.equals(a.getCorrect())) {
                    agg.earned += weight;
                    agg.correct++;
                } else {
                    agg.wrong++;
                }
                agg.total += weight;
            }
        }
        if (skipped > 0) {
            log.warn("掌握度折算跳过 {} 题（无知识点映射或已删除）, userId: {}", skipped, userId);
        }

        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<Long, PointAggregation> entry : aggMap.entrySet()) {
            PointAggregation agg = entry.getValue();
            if (agg.total == 0) {
                continue;
            }
            int mastery = (int) Math.round(100.0 * agg.earned / agg.total);
            upsert(userId, entry.getKey(), mastery, agg.correct, agg.wrong, now);
        }
    }

    @Override
    public Map<Long, Integer> recalcByBehavior(Long userId, List<Long> recordIds) {
        Map<Long, Integer> changed = new HashMap<>();
        if (userId == null || recordIds == null || recordIds.isEmpty()) {
            return changed;
        }
        List<Long> ids = recordIds.stream().filter(id -> id != null).distinct().toList();
        if (ids.isEmpty()) {
            return changed;
        }
        List<LearningRecord> records = learningRecordMapper.selectBatchIds(ids);
        if (records == null || records.isEmpty()) {
            return changed;
        }

        // 按知识点聚合本次行为对错（content 前缀约定见 docs/03 阶段5标注）
        Map<Long, BehaviorAggregation> aggMap = new HashMap<>();
        for (LearningRecord record : records) {
            if (!userId.equals(record.getUserId()) || record.getKnowledgePointId() == null) {
                continue;
            }
            Boolean correct = parseCorrectness(record.getRecordType(), record.getContent());
            if (correct == null) {
                continue;
            }
            BehaviorAggregation agg = aggMap.computeIfAbsent(record.getKnowledgePointId(), k -> new BehaviorAggregation());
            if (correct) {
                agg.correct++;
            } else {
                agg.wrong++;
            }
            if (record.getRecordTime() != null
                    && (agg.lastTime == null || record.getRecordTime().isAfter(agg.lastTime))) {
                agg.lastTime = record.getRecordTime();
            }
        }
        if (aggMap.isEmpty()) {
            return changed;
        }

        QueryWrapper<UserKnowledgeMastery> masteryWrapper = new QueryWrapper<>();
        masteryWrapper.eq("user_id", userId).in("knowledge_point_id", aggMap.keySet());
        Map<Long, UserKnowledgeMastery> rowMap = baseMapper.selectList(masteryWrapper).stream()
                .collect(Collectors.toMap(UserKnowledgeMastery::getKnowledgePointId, Function.identity(), (a, b) -> a));

        for (Map.Entry<Long, BehaviorAggregation> entry : aggMap.entrySet()) {
            Long pointId = entry.getKey();
            BehaviorAggregation agg = entry.getValue();
            int total = agg.correct + agg.wrong;
            if (total == 0) {
                continue;
            }
            double accuracy = (double) agg.correct / total;
            // 样本量饱和因子：不足 10 次的行为只做小幅调整，防止单次行为剧烈扰动
            double volume = Math.min(total, VOLUME_SATURATION) / (double) VOLUME_SATURATION;
            UserKnowledgeMastery row = rowMap.get(pointId);
            int current = row == null || row.getMasteryLevel() == null ? 0 : row.getMasteryLevel();
            int newMastery = (int) Math.round(Math.max(0, Math.min(100,
                    current + volume * (accuracy * 100 - current) * EMA_FACTOR)));

            if (row == null) {
                UserKnowledgeMastery m = new UserKnowledgeMastery();
                m.setUserId(userId);
                m.setKnowledgePointId(pointId);
                m.setMasteryLevel(newMastery);
                m.setCorrectCount(agg.correct);
                m.setWrongCount(agg.wrong);
                m.setLastPracticeTime(agg.lastTime);
                try {
                    baseMapper.insert(m);
                    changed.put(pointId, newMastery);
                } catch (DuplicateKeyException e) {
                    // 并发窗口（如懒迁移同时插入）：重查后按更新处理
                    log.warn("行为重算插入掌握度唯一键冲突，降级为更新, userId: {}, pointId: {}", userId, pointId);
                    QueryWrapper<UserKnowledgeMastery> single = new QueryWrapper<>();
                    single.eq("user_id", userId).eq("knowledge_point_id", pointId);
                    row = baseMapper.selectOne(single);
                    if (row == null) {
                        log.error("行为重算冲突重查仍为空, userId: {}, pointId: {}", userId, pointId);
                        continue;
                    }
                    applyBehaviorUpdate(row, agg, newMastery, changed, pointId);
                }
            } else {
                applyBehaviorUpdate(row, agg, newMastery, changed, pointId);
            }
        }

        // 闭环：行为重算后联动路线调整（active 路线中 mastery>=70 的节点自动完成）
        try {
            pathAdjustService.adjustByMastery(userId);
        } catch (Exception e) {
            log.warn("行为重算后路线调整失败（不阻断）, userId: {}", userId, e);
        }
        return changed;
    }

    private void applyBehaviorUpdate(UserKnowledgeMastery row, BehaviorAggregation agg,
                                     int newMastery, Map<Long, Integer> changed, Long pointId) {
        row.setCorrectCount((row.getCorrectCount() == null ? 0 : row.getCorrectCount()) + agg.correct);
        row.setWrongCount((row.getWrongCount() == null ? 0 : row.getWrongCount()) + agg.wrong);
        row.setMasteryLevel(newMastery);
        if (agg.lastTime != null) {
            row.setLastPracticeTime(agg.lastTime);
        }
        baseMapper.updateById(row);
        changed.put(pointId, newMastery);
    }

    /**
     * 行为对错解析（content 前缀约定）：practice「答对：」/「答错：」，code「AC：」计对、
     * 「WA：」「CE：」「RE：」「TLE：」计错，其余（learn/assess 等）返回 null 跳过
     */
    private static Boolean parseCorrectness(String recordType, String content) {
        if (content == null) {
            return null;
        }
        if ("practice".equals(recordType)) {
            if (content.startsWith("答对：")) {
                return Boolean.TRUE;
            }
            if (content.startsWith("答错：")) {
                return Boolean.FALSE;
            }
            return null;
        }
        if ("code".equals(recordType)) {
            if (content.startsWith("AC：")) {
                return Boolean.TRUE;
            }
            if (content.startsWith("WA：") || content.startsWith("CE：")
                    || content.startsWith("RE：") || content.startsWith("TLE：")) {
                return Boolean.FALSE;
            }
            return null;
        }
        return null;
    }

    /**
     * 覆盖式 upsert：有则更新（最新测评刷新），无则插入；并发冲突降级为更新
     */
    private void upsert(Long userId, Long pointId, int mastery, int correct, int wrong, LocalDateTime now) {
        QueryWrapper<UserKnowledgeMastery> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("knowledge_point_id", pointId).last("LIMIT 1");
        UserKnowledgeMastery row = baseMapper.selectOne(wrapper);
        if (row == null) {
            UserKnowledgeMastery m = new UserKnowledgeMastery();
            m.setUserId(userId);
            m.setKnowledgePointId(pointId);
            m.setMasteryLevel(mastery);
            m.setCorrectCount(correct);
            m.setWrongCount(wrong);
            m.setLastPracticeTime(now);
            try {
                baseMapper.insert(m);
            } catch (DuplicateKeyException e) {
                // 并发窗口（如同时触发懒迁移）：重查后按更新处理
                log.warn("掌握度插入唯一键冲突，降级为更新, userId: {}, pointId: {}", userId, pointId);
                row = baseMapper.selectOne(wrapper);
                if (row == null) {
                    log.error("掌握度冲突重查仍为空, userId: {}, pointId: {}", userId, pointId);
                    return;
                }
                applyUpdate(row, mastery, correct, wrong, now);
                baseMapper.updateById(row);
            }
        } else {
            applyUpdate(row, mastery, correct, wrong, now);
            baseMapper.updateById(row);
        }
    }

    private void applyUpdate(UserKnowledgeMastery row, int mastery, int correct, int wrong, LocalDateTime now) {
        row.setMasteryLevel(mastery);
        row.setCorrectCount(correct);
        row.setWrongCount(wrong);
        row.setLastPracticeTime(now);
    }

    /**
     * 懒迁移：由最近一次已完成测评的 answer_json 推导并持久化
     */
    private void migrateFromLatestRecord(Long userId) {
        QueryWrapper<AssessmentRecord> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("status", 1).orderByDesc("id").last("LIMIT 1");
        AssessmentRecord record = recordMapper.selectOne(wrapper);
        if (record == null) {
            return;
        }
        List<AssessmentAnswerItem> answers = parseAnswers(record.getAnswerJson());
        if (answers.isEmpty()) {
            return;
        }
        log.info("懒迁移用户知识点掌握度, userId: {}, recordId: {}", userId, record.getId());
        writeFromAssessment(userId, answers);
    }

    /**
     * 解析 answer_json（与 AssessmentServiceImpl.parseAnswers 同构，服务间保持独立）
     */
    private List<AssessmentAnswerItem> parseAnswers(String answerJson) {
        if (answerJson == null || answerJson.isBlank()) {
            return new ArrayList<>();
        }
        try {
            JSONObject obj = JSONUtil.parseObj(answerJson);
            JSONArray array = obj.getJSONArray("answers");
            if (array == null) {
                return new ArrayList<>();
            }
            return array.toList(AssessmentAnswerItem.class);
        } catch (Exception e) {
            log.error("answer_json 解析失败", e);
            return new ArrayList<>();
        }
    }

    private static String levelOf(Integer mastery) {
        if (mastery == null) {
            return "L1";
        }
        return mastery >= 70 ? "L3" : (mastery >= 40 ? "L2" : "L1");
    }

    /**
     * 分类名 → 测评语言 tag（知识分类的 5 个语言节点与 AssessmentLanguage 对齐）
     */
    private static String languageTagOf(String categoryName) {
        return Arrays.stream(AssessmentLanguage.values())
                .filter(l -> l.getName().equals(categoryName))
                .map(AssessmentLanguage::getTag)
                .findFirst()
                .orElse(null);
    }

    private static int languageSortOf(String categoryName) {
        return Arrays.stream(AssessmentLanguage.values())
                .filter(l -> l.getName().equals(categoryName))
                .findFirst()
                .map(l -> l.ordinal())
                .orElse(99);
    }

    /**
     * 单知识点得分聚合
     */
    private static class PointAggregation {
        private double earned = 0;
        private double total = 0;
        private int correct = 0;
        private int wrong = 0;
    }

    /**
     * 单知识点行为对错聚合
     */
    private static class BehaviorAggregation {
        private int correct = 0;
        private int wrong = 0;
        private LocalDateTime lastTime;
    }
}
