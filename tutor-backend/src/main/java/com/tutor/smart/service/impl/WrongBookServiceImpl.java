package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.ProblemMapper;
import com.tutor.smart.mapper.WrongQuestionMapper;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.WrongQuestion;
import com.tutor.smart.model.vo.WrongQuestionVO;
import com.tutor.smart.model.vo.WrongRetryQuestionVO;
import com.tutor.smart.model.vo.WrongRetryVO;
import com.tutor.smart.service.AiJudgeService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.WrongBookService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 错题本服务实现类
 */
@Service
@Slf4j
public class WrongBookServiceImpl extends ServiceImpl<WrongQuestionMapper, WrongQuestion> implements WrongBookService {

    /** 简答关键词判对阈值（与测评一致） */
    private static final int SHORT_ANSWER_PASS_SCORE = 60;

    /** 客观题题干截断长度 */
    private static final int STEM_ABBREVIATE_LENGTH = 80;

    @Autowired
    private AssessmentQuestionMapper questionMapper;

    @Autowired
    private ProblemMapper problemMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private AiJudgeService aiJudgeService;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private MasteryService masteryService;

    @Override
    public Page<WrongQuestionVO> page(Long userId, String questionType, Integer status, long current, long pageSize) {
        QueryWrapper<WrongQuestion> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId)
                .eq(StringUtils.isNotBlank(questionType), "question_type", questionType)
                .eq(status != null, "mastery_status", status)
                .orderByDesc("last_wrong_time");
        Page<WrongQuestion> page = this.baseMapper.selectPage(new Page<>(current, pageSize), wrapper);
        List<WrongQuestion> rows = page.getRecords();

        // 批量装配题目信息（客观题 / 编程题分路 JOIN）
        List<Long> objectiveIds = rows.stream().filter(r -> "objective".equals(r.getQuestionType()))
                .map(WrongQuestion::getProblemId).distinct().toList();
        List<Long> codeIds = rows.stream().filter(r -> "code".equals(r.getQuestionType()))
                .map(WrongQuestion::getProblemId).distinct().toList();
        Map<Long, AssessmentQuestion> objectiveMap = objectiveIds.isEmpty() ? Map.of()
                : questionMapper.selectBatchIds(objectiveIds).stream()
                        .collect(Collectors.toMap(AssessmentQuestion::getId, Function.identity(), (a, b) -> a));
        Map<Long, Problem> problemMap = codeIds.isEmpty() ? Map.of()
                : problemMapper.selectBatchIds(codeIds).stream()
                        .collect(Collectors.toMap(Problem::getId, Function.identity(), (a, b) -> a));
        List<Long> objectivePointIds = objectiveMap.values().stream()
                .map(AssessmentQuestion::getKnowledgePointId).filter(id -> id != null).distinct().toList();
        // 注意：MP selectBatchIds 不支持空集合，必须显式短路（错题本只有编程题错题时触发）
        Map<Long, KnowledgePoint> pointMap = objectivePointIds.isEmpty() ? Map.of()
                : pointMapper.selectBatchIds(objectivePointIds).stream()
                        .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));

        List<WrongQuestionVO> voList = new ArrayList<>(rows.size());
        for (WrongQuestion row : rows) {
            WrongQuestionVO vo = new WrongQuestionVO();
            vo.setId(row.getId());
            vo.setQuestionType(row.getQuestionType());
            vo.setQuestionId(row.getProblemId());
            vo.setWrongCount(row.getWrongCount());
            vo.setLastWrongTime(row.getLastWrongTime());
            vo.setMasteryStatus(row.getMasteryStatus());
            if ("objective".equals(row.getQuestionType())) {
                AssessmentQuestion q = objectiveMap.get(row.getProblemId());
                if (q != null) {
                    vo.setTitle(StringUtils.abbreviate(q.getStem(), STEM_ABBREVIATE_LENGTH));
                    vo.setType(q.getType());
                    vo.setDifficulty(q.getDifficulty());
                    vo.setKnowledgePointId(q.getKnowledgePointId());
                    KnowledgePoint point = q.getKnowledgePointId() == null ? null : pointMap.get(q.getKnowledgePointId());
                    vo.setKnowledgePointName(point == null ? null : point.getName());
                }
            } else {
                Problem p = problemMap.get(row.getProblemId());
                if (p != null) {
                    vo.setTitle(p.getTitle());
                    vo.setDifficulty(p.getDifficulty());
                }
            }
            voList.add(vo);
        }

        Page<WrongQuestionVO> voPage = new Page<>(current, pageSize, page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public void recordWrong(Long userId, String questionType, Long questionId) {
        if (userId == null || questionType == null || questionId == null) {
            return;
        }
        QueryWrapper<WrongQuestion> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).eq("question_type", questionType).eq("problem_id", questionId)
                .last("LIMIT 1");
        WrongQuestion row = this.baseMapper.selectOne(wrapper);
        LocalDateTime now = LocalDateTime.now();
        if (row == null) {
            WrongQuestion wq = new WrongQuestion();
            wq.setUserId(userId);
            wq.setQuestionType(questionType);
            wq.setProblemId(questionId);
            wq.setWrongCount(1);
            wq.setLastWrongTime(now);
            wq.setMasteryStatus(0);
            this.baseMapper.insert(wq);
        } else {
            row.setWrongCount((row.getWrongCount() == null ? 0 : row.getWrongCount()) + 1);
            row.setLastWrongTime(now);
            row.setMasteryStatus(0);
            this.baseMapper.updateById(row);
        }
    }

    @Override
    public void markMasteredByQuestion(Long userId, String questionType, Long questionId) {
        UpdateWrapper<WrongQuestion> wrapper = new UpdateWrapper<>();
        wrapper.eq("user_id", userId).eq("question_type", questionType)
                .eq("problem_id", questionId).eq("mastery_status", 0)
                .set("mastery_status", 1);
        this.baseMapper.update(null, wrapper);
    }

    @Override
    public void markStrengthened(Long userId, String questionType, Long questionId) {
        UpdateWrapper<WrongQuestion> wrapper = new UpdateWrapper<>();
        wrapper.eq("user_id", userId).eq("question_type", questionType)
                .eq("problem_id", questionId).ne("mastery_status", 2)
                .set("mastery_status", 2);
        this.baseMapper.update(null, wrapper);
    }

    @Override
    public WrongRetryVO retry(Long userId, Long id, String answer) {
        WrongQuestion row = getOwnedRow(userId, id);
        if (!"objective".equals(row.getQuestionType())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "编程题错题请前往编程实践重新提交代码");
        }
        AssessmentQuestion question = questionMapper.selectById(row.getProblemId());
        if (question == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        }

        // 权威判分：选择/判断精确比对，简答关键词判分
        boolean correct;
        String reason = null;
        if ("short_answer".equals(question.getType())) {
            AiJudgeService.JudgeResult judgeResult = aiJudgeService.judgeShortAnswerLocal(question, answer);
            correct = judgeResult.getScore() != null && judgeResult.getScore() >= SHORT_ANSWER_PASS_SCORE;
            reason = judgeResult.getReason();
        } else {
            String normalized = answer == null ? "" : answer.trim().toUpperCase(Locale.ROOT);
            correct = normalized.equals(StringUtils.defaultString(question.getCorrectAnswer()).trim().toUpperCase(Locale.ROOT));
        }

        // 更新错题状态
        row.setLastWrongTime(LocalDateTime.now());
        if (correct) {
            row.setMasteryStatus(2);
        } else {
            row.setWrongCount((row.getWrongCount() == null ? 0 : row.getWrongCount()) + 1);
            row.setMasteryStatus(0);
        }
        this.baseMapper.updateById(row);

        // 练习行为 + 掌握度行为重算
        Long recordId = learningRecordService.record(userId, "practice", question.getKnowledgePointId(), null,
                question.getId(), null, (correct ? "答对：" : "答错：") + question.getId());
        if (recordId != null) {
            try {
                masteryService.recalcByBehavior(userId, Collections.singletonList(recordId));
            } catch (Exception e) {
                log.warn("错题再练掌握度重算失败（不阻断）, userId: {}, wrongId: {}", userId, id, e);
            }
        }

        WrongRetryVO vo = new WrongRetryVO();
        vo.setCorrect(correct);
        vo.setCorrectAnswer(question.getCorrectAnswer());
        vo.setAnalysis(question.getAnalysis());
        vo.setReason(reason);
        vo.setMasteryStatus(row.getMasteryStatus());
        return vo;
    }

    @Override
    public WrongRetryQuestionVO getRetryQuestion(Long userId, Long id) {
        WrongQuestion row = getOwnedRow(userId, id);
        if (!"objective".equals(row.getQuestionType())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "编程题错题请前往编程实践重新提交代码");
        }
        AssessmentQuestion question = questionMapper.selectById(row.getProblemId());
        if (question == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        }
        WrongRetryQuestionVO vo = new WrongRetryQuestionVO();
        vo.setId(row.getId());
        vo.setType(question.getType());
        vo.setStem(question.getStem());
        if ("choice".equals(question.getType())) {
            vo.setOptions(List.of(question.getOptionA(), question.getOptionB(), question.getOptionC(), question.getOptionD()));
        } else if ("judge".equals(question.getType())) {
            vo.setOptions(List.of("正确", "错误"));
        } else {
            vo.setOptions(null);
        }
        return vo;
    }

    @Override
    public void markMastered(Long userId, Long id) {
        WrongQuestion row = getOwnedRow(userId, id);
        row.setMasteryStatus(1);
        this.baseMapper.updateById(row);
    }

    @Override
    public void remove(Long userId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        for (Long id : ids) {
            getOwnedRow(userId, id);
            this.baseMapper.deleteById(id);
        }
    }

    private WrongQuestion getOwnedRow(Long userId, Long id) {
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        WrongQuestion row = this.baseMapper.selectById(id);
        if (row == null || !row.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "错题记录不存在");
        }
        return row;
    }
}
