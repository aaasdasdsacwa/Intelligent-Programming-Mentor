package com.tutor.smart.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.StrengthenBatchMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.mapper.WrongQuestionMapper;
import com.tutor.smart.model.dto.StrengthenSubmitRequest;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.StrengthenBatch;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.entity.WrongQuestion;
import com.tutor.smart.model.vo.StrengthenPlanVO;
import com.tutor.smart.model.vo.StrengthenQuestionVO;
import com.tutor.smart.model.vo.StrengthenResultVO;
import com.tutor.smart.service.AiJudgeService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.StrengthenService;
import com.tutor.smart.service.WrongBookService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 强化训练服务实现类
 */
@Service
public class StrengthenServiceImpl implements StrengthenService {

    /** 薄弱点阈值（与推荐页一致） */
    private static final int WEAK_MASTERY_THRESHOLD = 40;

    /** 简答关键词判对阈值（与测评一致） */
    private static final int SHORT_ANSWER_PASS_SCORE = 60;

    private static final Map<String, Integer> DIFFICULTY_ORDER = Map.of("easy", 0, "medium", 1, "hard", 2);

    @Autowired
    private AssessmentQuestionMapper questionMapper;

    @Autowired
    private StrengthenBatchMapper batchMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private WrongQuestionMapper wrongQuestionMapper;

    @Autowired
    private AiJudgeService aiJudgeService;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private MasteryService masteryService;

    @Autowired
    private WrongBookService wrongBookService;

    @Override
    public StrengthenPlanVO getPlan(Long userId) {
        StrengthenPlanVO vo = new StrengthenPlanVO();
        QueryWrapper<UserKnowledgeMastery> masteryWrapper = new QueryWrapper<>();
        masteryWrapper.eq("user_id", userId).lt("mastery_level", WEAK_MASTERY_THRESHOLD)
                .orderByAsc("mastery_level").last("LIMIT 10");
        List<UserKnowledgeMastery> weakRows = masteryMapper.selectList(masteryWrapper);
        vo.setHasAssessment(!weakRows.isEmpty() || masteryMapper.selectCount(
                new QueryWrapper<UserKnowledgeMastery>().eq("user_id", userId)) > 0);

        if (!weakRows.isEmpty()) {
            Map<Long, KnowledgePoint> pointMap = pointMapper.selectBatchIds(
                            weakRows.stream().map(UserKnowledgeMastery::getKnowledgePointId).distinct().toList())
                    .stream().collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
            for (UserKnowledgeMastery row : weakRows) {
                KnowledgePoint point = pointMap.get(row.getKnowledgePointId());
                if (point == null) {
                    continue;
                }
                StrengthenPlanVO.WeakPointVO wp = new StrengthenPlanVO.WeakPointVO();
                wp.setPointId(point.getId());
                wp.setTag(point.getTag());
                wp.setName(point.getName());
                wp.setMasteryLevel(row.getMasteryLevel());
                vo.getWeakPoints().add(wp);
            }
        }

        QueryWrapper<WrongQuestion> wrongWrapper = new QueryWrapper<>();
        wrongWrapper.eq("user_id", userId);
        vo.setWrongCount(Math.toIntExact(wrongQuestionMapper.selectCount(wrongWrapper)));
        wrongWrapper.eq("mastery_status", 0);
        vo.setWrongUnmasteredCount(Math.toIntExact(wrongQuestionMapper.selectCount(wrongWrapper)));
        return vo;
    }

    @Override
    public List<StrengthenQuestionVO> generate(Long userId, Integer count, List<Long> pointIds) {
        int limit = Math.max(1, Math.min(30, count == null ? 10 : count));
        List<Long> points = resolvePointIds(userId, pointIds);
        if (points.isEmpty()) {
            return new ArrayList<>();
        }

        QueryWrapper<AssessmentQuestion> wrapper = new QueryWrapper<>();
        wrapper.in("knowledge_point_id", points);
        List<AssessmentQuestion> questions = questionMapper.selectList(wrapper);
        // 难度 easy→hard、id 升序（确定性）
        questions.sort(Comparator.comparingInt((AssessmentQuestion q) ->
                DIFFICULTY_ORDER.getOrDefault(q.getDifficulty(), 1)).thenComparingLong(AssessmentQuestion::getId));
        if (questions.size() > limit) {
            questions = questions.subList(0, limit);
        }
        if (questions.isEmpty()) {
            return List.of();
        }

        StrengthenBatch batch = new StrengthenBatch();
        batch.setUserId(userId);
        batch.setQuestionsJson(JSONUtil.toJsonStr(questions));
        batchMapper.insert(batch);

        Map<Long, KnowledgePoint> pointMap = pointMapper.selectBatchIds(points).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
        List<StrengthenQuestionVO> voList = new ArrayList<>(questions.size());
        for (AssessmentQuestion q : questions) {
            StrengthenQuestionVO vo = toQuestionVO(q, pointMap.get(q.getKnowledgePointId()));
            vo.setBatchId(batch.getId());
            voList.add(vo);
        }
        return voList;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public StrengthenResultVO submit(Long userId, StrengthenSubmitRequest request) {
        if (request.getBatchId() == null || request.getBatchId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "训练题组已失效，请重新生成");
        }
        // 同一题组的并发提交在数据库中串行，结果与学习记录共同提交。
        StrengthenBatch batch = batchMapper.selectOne(new QueryWrapper<StrengthenBatch>()
                .eq("id", request.getBatchId()).eq("user_id", userId).last("FOR UPDATE"));
        if (batch == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "训练题组不存在，请重新生成");
        }
        List<AssessmentQuestion> questions = JSONUtil.parseArray(batch.getQuestionsJson()).toList(AssessmentQuestion.class);
        Map<Long, String> submitted = new HashMap<>();
        for (StrengthenSubmitRequest.Item item : request.getQuestions()) {
            if (item == null || item.getQuestionId() == null || StringUtils.isBlank(item.getAnswer())
                    || submitted.putIfAbsent(item.getQuestionId(), item.getAnswer().trim()) != null) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "作答缺失或题目重复");
            }
        }
        List<String> answers = questions.stream().map(q -> submitted.get(q.getId())).toList();
        if (submitted.size() != questions.size() || answers.contains(null)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "提交的题目与训练题组不一致");
        }
        String answersJson = JSONUtil.toJsonStr(answers);
        if (batch.getResultJson() != null) {
            if (!answersJson.equals(batch.getAnswersJson())) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "该题组已提交，如需重练请重新生成");
            }
            return JSONUtil.toBean(batch.getResultJson(), StrengthenResultVO.class);
        }
        StrengthenResultVO result = gradeBatch(userId, questions, answers);
        batch.setAnswersJson(answersJson);
        batch.setResultJson(JSONUtil.toJsonStr(result));
        if (batchMapper.updateById(batch) != 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "训练结果保存失败，请重试");
        }
        return result;
    }

    private StrengthenResultVO gradeBatch(Long userId, List<AssessmentQuestion> questions, List<String> answers) {
        StrengthenResultVO vo = new StrengthenResultVO();

        // 触达知识点的重算前快照
        Map<Long, Integer> beforeMap = new HashMap<>();
        List<Long> touchedPoints = questions.stream().map(AssessmentQuestion::getKnowledgePointId)
                .filter(id -> id != null).distinct().toList();
        if (!touchedPoints.isEmpty()) {
            for (UserKnowledgeMastery row : masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                    .eq("user_id", userId).in("knowledge_point_id", touchedPoints))) {
                beforeMap.put(row.getKnowledgePointId(), row.getMasteryLevel());
            }
        }

        List<Long> recordIds = new ArrayList<>();
        int correctCount = 0;
        for (int i = 0; i < questions.size(); i++) {
            AssessmentQuestion q = questions.get(i);
            String answer = answers.get(i);

            // 权威判分：选择/判断精确比对，简答关键词判分
            boolean correct;
            if ("short_answer".equals(q.getType())) {
                AiJudgeService.JudgeResult judgeResult = aiJudgeService.judgeShortAnswerLocal(q, answer);
                correct = judgeResult.getScore() != null && judgeResult.getScore() >= SHORT_ANSWER_PASS_SCORE;
            } else {
                String normalized = answer == null ? "" : answer.trim().toUpperCase(Locale.ROOT);
                correct = normalized.equals(StringUtils.defaultString(q.getCorrectAnswer()).trim().toUpperCase(Locale.ROOT));
            }
            if (correct) {
                correctCount++;
            }

            // 练习行为记录（content 前缀约定：答对：/答错：）
            Long recordId = learningRecordService.record(userId, "practice", q.getKnowledgePointId(), null,
                    q.getId(), null, (correct ? "答对：" : "答错：") + q.getId());
            if (recordId == null) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "练习记录保存失败，请重试");
            }
            recordIds.add(recordId);

            // 错题本联动
            if (correct) {
                wrongBookService.markStrengthened(userId, "objective", q.getId());
            } else {
                wrongBookService.recordWrong(userId, "objective", q.getId());
            }

            StrengthenResultVO.QuestionFeedback feedback = new StrengthenResultVO.QuestionFeedback();
            feedback.setQuestionId(q.getId());
            feedback.setCorrect(correct);
            feedback.setCorrectAnswer(q.getCorrectAnswer());
            feedback.setAnalysis(q.getAnalysis());
            vo.getFeedbacks().add(feedback);
        }

        // 掌握度行为重算（内部联动路线调整）
        Map<Long, Integer> afterMap = masteryService.recalcByBehavior(userId, recordIds);

        // 知识点掌握度变化（selectBatchIds 不支持空集合，显式短路）
        Map<Long, KnowledgePoint> pointMap = touchedPoints.isEmpty() ? Map.of()
                : pointMapper.selectBatchIds(touchedPoints).stream()
                        .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
        for (Long pointId : touchedPoints) {
            Integer before = beforeMap.getOrDefault(pointId, 0);
            Integer after = afterMap.getOrDefault(pointId, before);
            if (!before.equals(after)) {
                StrengthenResultVO.PointChange change = new StrengthenResultVO.PointChange();
                change.setPointId(pointId);
                KnowledgePoint point = pointMap.get(pointId);
                change.setPointName(point == null ? null : point.getName());
                change.setBefore(before);
                change.setAfter(after);
                vo.getPointChanges().add(change);
            }
        }

        int total = questions.size();
        vo.setTotal(total);
        vo.setCorrectCount(correctCount);
        vo.setAccuracy(total == 0 ? 0 : (int) Math.round(100.0 * correctCount / total));
        return vo;
    }

    /**
     * 训练知识点候选：优先使用指定知识点；缺省时取薄弱点（mastery<40）∪ 未掌握客观错题的知识点
     */
    private List<Long> resolvePointIds(Long userId, List<Long> pointIds) {
        if (pointIds != null && !pointIds.isEmpty()) {
            return pointIds.stream().filter(id -> id != null).distinct().toList();
        }
        List<Long> points = new ArrayList<>();
        List<UserKnowledgeMastery> weakRows = masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                .eq("user_id", userId).lt("mastery_level", WEAK_MASTERY_THRESHOLD));
        points.addAll(weakRows.stream().map(UserKnowledgeMastery::getKnowledgePointId).filter(id -> id != null).toList());
        List<WrongQuestion> wrongRows = wrongQuestionMapper.selectList(new QueryWrapper<WrongQuestion>()
                .eq("user_id", userId).eq("question_type", "objective").eq("mastery_status", 0));
        List<Long> wrongQuestionIds = wrongRows.stream().map(WrongQuestion::getProblemId).toList();
        if (!wrongQuestionIds.isEmpty()) {
            questionMapper.selectBatchIds(wrongQuestionIds).stream()
                    .map(AssessmentQuestion::getKnowledgePointId)
                    .filter(id -> id != null)
                    .forEach(points::add);
        }
        return points.stream().distinct().toList();
    }

    private StrengthenQuestionVO toQuestionVO(AssessmentQuestion q, KnowledgePoint point) {
        StrengthenQuestionVO vo = new StrengthenQuestionVO();
        vo.setQuestionId(q.getId());
        vo.setType(q.getType());
        vo.setDifficulty(q.getDifficulty());
        vo.setStem(q.getStem());
        if ("choice".equals(q.getType())) {
            vo.setOptions(List.of(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()));
        } else if ("judge".equals(q.getType())) {
            vo.setOptions(List.of("正确", "错误"));
        } else {
            vo.setOptions(null);
        }
        vo.setCorrectAnswer(q.getCorrectAnswer());
        vo.setAnalysis(q.getAnalysis());
        vo.setThemeName(q.getThemeName());
        vo.setPointId(q.getKnowledgePointId());
        vo.setPointName(point == null ? null : point.getName());
        return vo;
    }
}
