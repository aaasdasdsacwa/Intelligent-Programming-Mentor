package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.SseUtils;
import com.tutor.smart.mapper.AiAnalysisRecordMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.CodeSubmissionMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.mapper.WrongQuestionMapper;
import com.tutor.smart.model.dto.AnalysisRequest;
import com.tutor.smart.model.entity.AiAnalysisRecord;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.CodeSubmission;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.entity.WrongQuestion;
import com.tutor.smart.model.vo.AnalysisRecordVO;
import com.tutor.smart.service.AnalysisService;
import com.tutor.smart.service.ProblemService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.output.Response;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 代码分析服务实现类
 */
@Service
@Slf4j
public class AnalysisServiceImpl implements AnalysisService {

    /** 判题状态码 → 文案（与 code_submission.status 枚举一致） */
    private static final Map<Integer, String> STATUS_TEXT = Map.of(
            0, "通过 (AC)",
            1, "答案错误 (WA)",
            2, "编译错误 (CE)",
            3, "运行异常 (RE)",
            4, "运行超时 (TLE)");

    /** 流式分析超时（报告较长，放宽到 3 分钟） */
    private static final long STREAM_TIMEOUT = 180_000L;

    @Autowired
    private StreamingChatLanguageModel streamingChatModel;

    @Autowired
    private ProblemService problemService;

    @Autowired
    private CodeSubmissionMapper codeSubmissionMapper;

    @Autowired
    private AiAnalysisRecordMapper analysisRecordMapper;

    @Autowired
    private ProblemKnowledgeMapper problemKnowledgeMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private WrongQuestionMapper wrongQuestionMapper;

    @Value("${langchain4j.open-ai.chat-model.model-name}")
    private String modelName;

    @Override
    public SseEmitter analyzeStream(Long userId, AnalysisRequest analysisRequest) {
        AnalysisTarget target = resolveTarget(userId, analysisRequest);
        String prompt = buildPrompt(userId, target);

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT);
        StringBuilder reportBuffer = new StringBuilder();

        try {
            // 先把分析对象的元信息推给前端，报告还没生成时页面就能把头部渲染出来
            Map<String, Object> meta = new HashMap<>();
            meta.put("problemId", target.getProblem().getId());
            meta.put("problemTitle", target.getProblem().getTitle());
            meta.put("language", target.getLanguage());
            meta.put("status", target.getStatus());
            meta.put("targetType", target.getTargetType());
            SseUtils.sendEvent(emitter, "meta", meta);
        } catch (Exception e) {
            log.warn("代码分析元信息事件发送失败, userId: {}", userId, e);
        }

        streamingChatModel.generate(prompt, new StreamingResponseHandler<AiMessage>() {
            @Override
            public void onNext(String token) {
                reportBuffer.append(token);
                try {
                    SseUtils.sendToken(emitter, token);
                } catch (Exception e) {
                    log.warn("代码分析流式推送失败, userId: {}", userId, e);
                }
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                Long recordId = saveRecord(userId, target, reportBuffer.toString());
                try {
                    SseUtils.sendEvent(emitter, "complete", Map.of("recordId", recordId == null ? 0L : recordId));
                    emitter.complete();
                } catch (Exception e) {
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(Throwable error) {
                log.error("AI 代码分析生成异常, userId: {}", userId, error);
                try {
                    SseUtils.sendEvent(emitter, "error", Map.of("message", "AI 诊断服务异常，请稍后再试"));
                } catch (Exception e) {
                    log.error("代码分析错误事件发送失败", e);
                }
                emitter.completeWithError(error);
            }
        });

        return emitter;
    }

    @Override
    public List<AnalysisRecordVO> listRecords(Long userId, Integer limit) {
        QueryWrapper<AiAnalysisRecord> wrapper = new QueryWrapper<>();
        // 阶段7 起学习报告的 AI 总结也存在这张表，但它不属于代码诊断历史，这里排除掉
        wrapper.eq("user_id", userId).ne("target_type", "report").orderByDesc("id")
                .last("LIMIT " + (limit == null || limit <= 0 || limit > 100 ? 30 : limit));
        List<AiAnalysisRecord> rows = analysisRecordMapper.selectList(wrapper);
        if (rows.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, String> titleMap = loadProblemTitles(rows.stream()
                .map(AiAnalysisRecord::getProblemId).filter(id -> id != null).distinct().toList());
        return rows.stream().map(row -> toVO(row, titleMap.get(row.getProblemId()), false))
                .collect(Collectors.toList());
    }

    @Override
    public AnalysisRecordVO getRecord(Long userId, Long id) {
        AiAnalysisRecord record = requireOwnedRecord(userId, id);
        Map<Long, String> titleMap = loadProblemTitles(
                record.getProblemId() == null ? List.of() : List.of(record.getProblemId()));
        return toVO(record, titleMap.get(record.getProblemId()), true);
    }

    @Override
    public void deleteRecord(Long userId, Long id) {
        requireOwnedRecord(userId, id);
        analysisRecordMapper.deleteById(id);
    }

    // ==================== 目标解析 ====================

    /**
     * 统一解析分析目标：走提交记录时代码与判题结果全部以库里的为准，前端传什么都不影响
     */
    private AnalysisTarget resolveTarget(Long userId, AnalysisRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "分析参数不能为空");
        }
        AnalysisTarget target = new AnalysisTarget();

        if (request.getSubmissionId() != null && request.getSubmissionId() > 0) {
            CodeSubmission submit = codeSubmissionMapper.selectById(request.getSubmissionId());
            if (submit == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "提交记录不存在");
            }
            if (!submit.getUserId().equals(userId)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权分析他人的提交");
            }
            target.setTargetType("submission");
            target.setTargetId(submit.getId());
            target.setCode(submit.getCode());
            target.setLanguage(submit.getLanguage());
            target.setErrorMsg(submit.getErrorMsg());
            target.setStatus(submit.getStatus());
            target.setProblem(requireProblem(submit.getProblemId()));
            return target;
        }

        if (request.getProblemId() == null || StringUtils.isBlank(request.getCode())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择一条提交记录，或提供题目与代码");
        }
        target.setTargetType("problem");
        target.setTargetId(request.getProblemId());
        target.setCode(request.getCode());
        target.setLanguage(StringUtils.isBlank(request.getLanguage()) ? "java" : request.getLanguage());
        target.setErrorMsg(request.getErrorMsg());
        target.setProblem(requireProblem(request.getProblemId()));
        return target;
    }

    private Problem requireProblem(Long problemId) {
        Problem problem = problemId == null ? null : problemService.getById(problemId);
        if (problem == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "关联题目不存在");
        }
        return problem;
    }

    // ==================== Prompt 组装 ====================

    private String buildPrompt(Long userId, AnalysisTarget target) {
        Problem problem = target.getProblem();
        StringBuilder prompt = new StringBuilder();

        prompt.append("你是一位资深编程导师，擅长代码诊断与逻辑重构。请结合题目、学生代码、判题结果")
                .append("以及他过去在这道题和相关知识点上的表现，给出一份有针对性的诊断报告。\n\n");

        prompt.append("【题目】").append(problem.getTitle()).append('\n')
                .append(problem.getDescription()).append('\n')
                .append("输入样例：").append(problem.getInputCase()).append('\n')
                .append("输出样例：").append(problem.getOutputCase()).append("\n\n");

        prompt.append("【学生提交的代码】(").append(target.getLanguage()).append(")\n")
                .append("```").append(target.getLanguage()).append('\n')
                .append(target.getCode()).append("\n```\n\n");

        if (target.getStatus() != null) {
            prompt.append("【本次判题结果】").append(STATUS_TEXT.getOrDefault(target.getStatus(), "未知")).append('\n');
        }
        if (StringUtils.isNotBlank(target.getErrorMsg())) {
            prompt.append("【报错信息】\n").append(target.getErrorMsg()).append('\n');
        }
        prompt.append('\n').append(buildHistoryBlock(userId, target)).append('\n');

        prompt.append("""
                请按以下结构输出 Markdown 报告：
                1. **总体评价**：完成度与逻辑亮点，一两句话说清楚。
                2. **问题定位**：逐条指出 bug、边界遗漏、死循环风险；若有报错，解释报错的根因而不是复述报错。
                3. **复杂度分析**：时间与空间复杂度，并说明瓶颈在哪一行。
                4. **和历史表现的联系**：结合上面的历史数据，指出这次的问题是否是老毛病，对应哪个知识点需要补。
                5. **改进方向**：给出具体的重构方向，可用伪代码或文字点拨。
                **重要纪律：绝对不要给出完整的、可以直接提交通过的题解代码，要让学生自己改完这一版。**""");
        return prompt.toString();
    }

    /**
     * 历史表现块 —— 这是与阶段 1 单纯 Code Review 的本质差别
     */
    private String buildHistoryBlock(Long userId, AnalysisTarget target) {
        Long problemId = target.getProblem().getId();
        StringBuilder block = new StringBuilder("【该生的历史表现】\n");

        List<CodeSubmission> submits = codeSubmissionMapper.selectList(new QueryWrapper<CodeSubmission>()
                .eq("user_id", userId).eq("problem_id", problemId).orderByDesc("id").last("LIMIT 20"));
        if (submits.isEmpty()) {
            block.append("- 这道题是首次提交，没有历史记录\n");
        } else {
            long acCount = submits.stream().filter(s -> Integer.valueOf(0).equals(s.getStatus())).count();
            block.append("- 本题历史提交 ").append(submits.size()).append(" 次，其中通过 ").append(acCount).append(" 次\n");
            String failureDistribution = submits.stream()
                    .filter(s -> !Integer.valueOf(0).equals(s.getStatus()))
                    .collect(Collectors.groupingBy(s -> STATUS_TEXT.getOrDefault(s.getStatus(), "未知"),
                            Collectors.counting()))
                    .entrySet().stream()
                    .map(entry -> entry.getKey() + " " + entry.getValue() + " 次")
                    .collect(Collectors.joining("、"));
            if (StringUtils.isNotBlank(failureDistribution)) {
                block.append("- 失败分布：").append(failureDistribution).append('\n');
            }
            submits.stream()
                    .filter(s -> !Integer.valueOf(0).equals(s.getStatus()) && StringUtils.isNotBlank(s.getErrorMsg())
                            && !s.getId().equals(target.getTargetId()))
                    .findFirst()
                    .ifPresent(s -> block.append("- 上一次失败的报错：")
                            .append(StringUtils.abbreviate(s.getErrorMsg().replaceAll("\\s+", " "), 200)).append('\n'));
        }

        WrongQuestion wrong = wrongQuestionMapper.selectOne(new QueryWrapper<WrongQuestion>()
                .eq("user_id", userId).eq("question_type", "code").eq("problem_id", problemId).last("LIMIT 1"));
        if (wrong != null) {
            block.append("- 错题本记录：累计答错 ").append(wrong.getWrongCount()).append(" 次，当前状态")
                    .append(masteryStatusText(wrong.getMasteryStatus())).append('\n');
        }

        List<KnowledgePoint> points = listProblemPoints(problemId);
        if (points.isEmpty()) {
            block.append("- 本题暂未关联知识点\n");
        } else {
            Map<Long, Integer> masteryMap = loadMastery(userId,
                    points.stream().map(KnowledgePoint::getId).toList());
            block.append("- 本题考察知识点与掌握度：").append(points.stream()
                    .map(point -> point.getName() + "("
                            + (masteryMap.containsKey(point.getId()) ? masteryMap.get(point.getId()) + "分" : "暂无数据")
                            + ")")
                    .collect(Collectors.joining("、"))).append('\n');
        }
        return block.toString();
    }

    private String masteryStatusText(Integer status) {
        if (Integer.valueOf(1).equals(status)) {
            return "已掌握";
        }
        if (Integer.valueOf(2).equals(status)) {
            return "已加强";
        }
        return "未掌握";
    }

    // ==================== 落库与查询 ====================

    private Long saveRecord(Long userId, AnalysisTarget target, String content) {
        if (StringUtils.isBlank(content)) {
            return null;
        }
        try {
            AiAnalysisRecord record = new AiAnalysisRecord();
            record.setUserId(userId);
            record.setTargetType(target.getTargetType());
            record.setTargetId(target.getTargetId());
            record.setProblemId(target.getProblem().getId());
            record.setAnalysisContent(content);
            record.setModel(modelName);
            analysisRecordMapper.insert(record);
            return record.getId();
        } catch (Exception e) {
            // 报告已经推给前端了，存档失败不该表现为一次失败的诊断
            log.warn("AI 分析记录落库失败, userId: {}", userId, e);
            return null;
        }
    }

    private AiAnalysisRecord requireOwnedRecord(Long userId, Long id) {
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        AiAnalysisRecord record = analysisRecordMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "分析记录不存在");
        }
        if (!record.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权访问该分析记录");
        }
        return record;
    }

    private AnalysisRecordVO toVO(AiAnalysisRecord record, String problemTitle, boolean withContent) {
        AnalysisRecordVO vo = new AnalysisRecordVO();
        vo.setId(record.getId());
        vo.setTargetType(record.getTargetType());
        vo.setTargetId(record.getTargetId());
        vo.setProblemId(record.getProblemId());
        vo.setProblemTitle(problemTitle);
        vo.setModel(record.getModel());
        vo.setCreateTime(record.getCreateTime());
        if (withContent) {
            vo.setAnalysisContent(record.getAnalysisContent());
        }
        return vo;
    }

    private Map<Long, String> loadProblemTitles(List<Long> problemIds) {
        if (problemIds.isEmpty()) {
            return Map.of();
        }
        return problemService.listByIds(problemIds).stream()
                .collect(Collectors.toMap(Problem::getId, Problem::getTitle, (a, b) -> a));
    }

    private List<KnowledgePoint> listProblemPoints(Long problemId) {
        List<Long> pointIds = problemKnowledgeMapper.selectList(new QueryWrapper<ProblemKnowledge>()
                        .eq("problem_id", problemId)).stream()
                .map(ProblemKnowledge::getKnowledgePointId).distinct().toList();
        if (pointIds.isEmpty()) {
            return new ArrayList<>();
        }
        return pointMapper.selectBatchIds(pointIds);
    }

    private Map<Long, Integer> loadMastery(Long userId, List<Long> pointIds) {
        if (pointIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> masteryMap = new HashMap<>();
        for (UserKnowledgeMastery row : masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                .eq("user_id", userId).in("knowledge_point_id", pointIds))) {
            masteryMap.put(row.getKnowledgePointId(), row.getMasteryLevel());
        }
        return masteryMap;
    }

    /**
     * 解析后的分析目标（代码、判题结果、题目一次性备齐）
     */
    @Data
    private static class AnalysisTarget {
        private String targetType;
        private Long targetId;
        private Problem problem;
        private String code;
        private String language;
        private String errorMsg;
        private Integer status;
    }
}
