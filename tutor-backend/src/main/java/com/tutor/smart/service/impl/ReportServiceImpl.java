package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.common.SseUtils;
import com.tutor.smart.mapper.AiAnalysisRecordMapper;
import com.tutor.smart.mapper.CodeSubmissionMapper;
import com.tutor.smart.mapper.KnowledgeCategoryMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.LearningPathMapper;
import com.tutor.smart.mapper.LearningRecordMapper;
import com.tutor.smart.mapper.ProblemMapper;
import com.tutor.smart.mapper.StudySessionMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.mapper.WrongQuestionMapper;
import com.tutor.smart.model.entity.AiAnalysisRecord;
import com.tutor.smart.model.entity.CodeSubmission;
import com.tutor.smart.model.entity.KnowledgeCategory;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.LearningRecord;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.StudySession;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.entity.WrongQuestion;
import com.tutor.smart.model.vo.LearningReportVO;
import com.tutor.smart.service.ReportService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 学习报告服务实现（阶段7）
 *
 * <p>数据全部由阶段 4/5 已经在跑的表聚合而来：learning_record 提供行为与热力图，
 * code_submission 提供判题趋势，user_knowledge_mastery 提供雷达与强弱项，
 * 本服务只做读侧聚合，不写任何业务数据。</p>
 */
@Service
@Slf4j
public class ReportServiceImpl implements ReportService {

    /** 热力图回看窗口 */
    private static final int HEATMAP_DAYS = 365;

    /** 趋势图窗口 */
    private static final int TREND_DAYS = 30;

    /** 掌握度达标线，与阶段5 MasteryOverview 的口径保持一致 */
    private static final int MASTERED_LINE = 70;

    /** 雷达最多 8 维，多了图会糊 */
    private static final int RADAR_MAX_DIM = 8;

    private static final int TOP_POINT_SIZE = 5;

    private static final long STREAM_TIMEOUT = 180_000L;

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("MM-dd");

    private static final Map<String, String> BEHAVIOR_TEXT = Map.of(
            "learn", "知识学习",
            "practice", "练习测评",
            "code", "编程实战",
            "assess", "能力测评");

    private static final Map<String, String> DIFFICULTY_TEXT = Map.of(
            "easy", "简单",
            "medium", "中等",
            "hard", "困难");

    @Autowired
    private LearningRecordMapper learningRecordMapper;

    @Autowired
    private StudySessionMapper studySessionMapper;

    @Autowired
    private CodeSubmissionMapper codeSubmissionMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private KnowledgeCategoryMapper categoryMapper;

    @Autowired
    private WrongQuestionMapper wrongQuestionMapper;

    @Autowired
    private LearningPathMapper learningPathMapper;

    @Autowired
    private ProblemMapper problemMapper;

    @Autowired
    private AiAnalysisRecordMapper analysisRecordMapper;

    @Autowired
    private StreamingChatLanguageModel streamingChatModel;

    @Value("${langchain4j.open-ai.chat-model.model-name}")
    private String modelName;

    @Override
    public LearningReportVO getReport(Long userId) {
        LearningReportVO report = new LearningReportVO();

        List<LearningRecord> records = listRecentRecords(userId);
        List<CodeSubmission> submissions = listSubmissions(userId);
        List<UserKnowledgeMastery> masteries = masteryMapper.selectList(
                new QueryWrapper<UserKnowledgeMastery>().eq("user_id", userId));

        fillHeatmapAndStreak(report, records);
        fillBehaviorDistribution(report, records);
        fillSubmissionStats(report, submissions);
        fillTrend(report, submissions);
        fillDifficultyStats(report, submissions);
        fillMastery(report, masteries);
        fillDuration(report, userId, records);
        fillWrongAndPath(report, userId);

        return report;
    }

    @Override
    public SseEmitter aiSummaryStream(Long userId) {
        LearningReportVO report = getReport(userId);
        String prompt = buildSummaryPrompt(report);

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT);
        StringBuilder buffer = new StringBuilder();

        streamingChatModel.generate(prompt, new StreamingResponseHandler<AiMessage>() {
            @Override
            public void onNext(String token) {
                buffer.append(token);
                try {
                    SseUtils.sendToken(emitter, token);
                } catch (Exception e) {
                    log.warn("学习报告流式推送失败, userId: {}", userId, e);
                }
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                saveSummary(userId, buffer.toString());
                try {
                    emitter.complete();
                } catch (Exception e) {
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(Throwable error) {
                log.error("AI 学习总结生成异常, userId: {}", userId, error);
                try {
                    SseUtils.sendEvent(emitter, "error", Map.of("message", "AI 总结服务异常，请稍后再试"));
                } catch (Exception e) {
                    log.error("学习报告错误事件发送失败", e);
                }
                emitter.completeWithError(error);
            }
        });

        return emitter;
    }

    // ==================== 数据装配 ====================

    private List<LearningRecord> listRecentRecords(Long userId) {
        return learningRecordMapper.selectList(new QueryWrapper<LearningRecord>()
                .eq("user_id", userId)
                .ge("record_time", LocalDate.now().minusDays(HEATMAP_DAYS).atStartOfDay()));
    }

    private List<CodeSubmission> listSubmissions(Long userId) {
        return codeSubmissionMapper.selectList(new QueryWrapper<CodeSubmission>().eq("user_id", userId));
    }

    /**
     * 热力图 + 学习天数 + 连续天数。三者同源于"有行为的日期集合"，一次遍历算完
     */
    private void fillHeatmapAndStreak(LearningReportVO report, List<LearningRecord> records) {
        Map<LocalDate, Integer> dayCount = new HashMap<>();
        for (LearningRecord record : records) {
            LocalDateTime time = record.getRecordTime() != null ? record.getRecordTime() : record.getCreateTime();
            if (time == null) {
                continue;
            }
            dayCount.merge(time.toLocalDate(), 1, Integer::sum);
        }

        List<LearningReportVO.HeatmapItemVO> heatmap = dayCount.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    LearningReportVO.HeatmapItemVO item = new LearningReportVO.HeatmapItemVO();
                    item.setDate(entry.getKey().format(DAY));
                    item.setCount(entry.getValue());
                    return item;
                }).toList();
        report.setHeatmap(heatmap);

        LearningReportVO.StatsVO stats = report.getStats();
        stats.setStudyDays(dayCount.size());

        Set<LocalDate> days = new TreeSet<>(dayCount.keySet());
        stats.setMaxStreak(calcMaxStreak(days));
        stats.setCurrentStreak(calcCurrentStreak(days));
    }

    private int calcMaxStreak(Set<LocalDate> sortedDays) {
        int best = 0;
        int current = 0;
        LocalDate previous = null;
        for (LocalDate day : sortedDays) {
            current = (previous != null && previous.plusDays(1).equals(day)) ? current + 1 : 1;
            previous = day;
            best = Math.max(best, current);
        }
        return best;
    }

    /**
     * 今天还没学不算断签，从昨天往回数；今天学过就从今天往回数
     */
    private int calcCurrentStreak(Set<LocalDate> days) {
        LocalDate cursor = LocalDate.now();
        if (!days.contains(cursor)) {
            cursor = cursor.minusDays(1);
            if (!days.contains(cursor)) {
                return 0;
            }
        }
        int streak = 0;
        while (days.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private void fillBehaviorDistribution(LearningReportVO report, List<LearningRecord> records) {
        Map<String, Long> grouped = records.stream()
                .filter(r -> StringUtils.isNotBlank(r.getRecordType()))
                .collect(Collectors.groupingBy(LearningRecord::getRecordType, Collectors.counting()));

        List<LearningReportVO.CountItemVO> distribution = new ArrayList<>();
        grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(entry -> {
                    LearningReportVO.CountItemVO item = new LearningReportVO.CountItemVO();
                    item.setName(BEHAVIOR_TEXT.getOrDefault(entry.getKey(), entry.getKey()));
                    item.setValue(entry.getValue().intValue());
                    distribution.add(item);
                });
        report.setBehaviorDistribution(distribution);
    }

    private void fillSubmissionStats(LearningReportVO report, List<CodeSubmission> submissions) {
        LearningReportVO.StatsVO stats = report.getStats();
        stats.setSubmitCount(submissions.size());

        List<CodeSubmission> accepted = submissions.stream()
                .filter(s -> Integer.valueOf(0).equals(s.getStatus())).toList();
        stats.setAcceptedCount(accepted.size());
        stats.setAcceptRate(submissions.isEmpty() ? 0
                : (int) Math.round(accepted.size() * 100.0 / submissions.size()));
        stats.setSolvedProblemCount((int) accepted.stream()
                .map(CodeSubmission::getProblemId).distinct().count());
    }

    /**
     * 近 30 日趋势。没提交的日期也要补 0，否则折线会把空档直接连过去，看不出中断
     */
    private void fillTrend(LearningReportVO report, List<CodeSubmission> submissions) {
        LocalDate from = LocalDate.now().minusDays(TREND_DAYS - 1L);
        Map<LocalDate, int[]> buckets = new LinkedHashMap<>();
        for (int i = 0; i < TREND_DAYS; i++) {
            buckets.put(from.plusDays(i), new int[2]);
        }
        for (CodeSubmission submission : submissions) {
            if (submission.getCreateTime() == null) {
                continue;
            }
            int[] bucket = buckets.get(submission.getCreateTime().toLocalDate());
            if (bucket == null) {
                continue;
            }
            bucket[0]++;
            if (Integer.valueOf(0).equals(submission.getStatus())) {
                bucket[1]++;
            }
        }

        List<LearningReportVO.TrendItemVO> trend = buckets.entrySet().stream().map(entry -> {
            LearningReportVO.TrendItemVO item = new LearningReportVO.TrendItemVO();
            item.setDate(entry.getKey().format(SHORT_DAY));
            item.setSubmitCount(entry.getValue()[0]);
            item.setAcceptedCount(entry.getValue()[1]);
            return item;
        }).toList();
        report.setTrend(trend);
    }

    private void fillDifficultyStats(LearningReportVO report, List<CodeSubmission> submissions) {
        if (submissions.isEmpty()) {
            return;
        }
        List<Long> problemIds = submissions.stream()
                .map(CodeSubmission::getProblemId).filter(id -> id != null).distinct().toList();
        if (problemIds.isEmpty()) {
            // selectBatchIds 传空集合会拼出非法的 IN ()
            return;
        }
        Map<Long, String> difficultyMap = problemMapper.selectBatchIds(problemIds).stream()
                .collect(Collectors.toMap(Problem::getId,
                        p -> StringUtils.defaultIfBlank(p.getDifficulty(), "unknown"), (a, b) -> a));

        Map<String, int[]> grouped = new LinkedHashMap<>();
        for (String key : List.of("easy", "medium", "hard")) {
            grouped.put(key, new int[2]);
        }
        for (CodeSubmission submission : submissions) {
            String difficulty = difficultyMap.getOrDefault(submission.getProblemId(), "unknown");
            int[] bucket = grouped.computeIfAbsent(difficulty, k -> new int[2]);
            bucket[0]++;
            if (Integer.valueOf(0).equals(submission.getStatus())) {
                bucket[1]++;
            }
        }

        List<LearningReportVO.DifficultyStatVO> stats = grouped.entrySet().stream()
                .filter(entry -> entry.getValue()[0] > 0)
                .map(entry -> {
                    LearningReportVO.DifficultyStatVO item = new LearningReportVO.DifficultyStatVO();
                    item.setDifficulty(DIFFICULTY_TEXT.getOrDefault(entry.getKey(), entry.getKey()));
                    item.setSubmitCount(entry.getValue()[0]);
                    item.setAcceptedCount(entry.getValue()[1]);
                    return item;
                }).toList();
        report.setDifficultyStats(stats);
    }

    /**
     * 雷达维度 = 该用户已测知识点所属的主题分类。分类是阶段4 就建好的两层树，
     * 直接拿来当能力维度，比凭空造 8 个维度更有解释力
     */
    private void fillMastery(LearningReportVO report, List<UserKnowledgeMastery> masteries) {
        LearningReportVO.StatsVO stats = report.getStats();
        if (masteries.isEmpty()) {
            return;
        }

        stats.setTestedPointCount(masteries.size());
        stats.setMasteredPointCount((int) masteries.stream()
                .filter(m -> m.getMasteryLevel() != null && m.getMasteryLevel() >= MASTERED_LINE).count());
        stats.setAvgMastery((int) Math.round(masteries.stream()
                .filter(m -> m.getMasteryLevel() != null)
                .mapToInt(UserKnowledgeMastery::getMasteryLevel).average().orElse(0)));

        List<Long> pointIds = masteries.stream()
                .map(UserKnowledgeMastery::getKnowledgePointId).filter(id -> id != null).distinct().toList();
        if (pointIds.isEmpty()) {
            return;
        }
        Map<Long, KnowledgePoint> pointMap = pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, p -> p, (a, b) -> a));

        // 强弱项
        List<LearningReportVO.PointScoreVO> scored = masteries.stream()
                .filter(m -> m.getMasteryLevel() != null && pointMap.containsKey(m.getKnowledgePointId()))
                .map(m -> {
                    LearningReportVO.PointScoreVO vo = new LearningReportVO.PointScoreVO();
                    vo.setPointId(m.getKnowledgePointId());
                    vo.setName(pointMap.get(m.getKnowledgePointId()).getName());
                    vo.setMasteryLevel(m.getMasteryLevel());
                    return vo;
                }).toList();
        report.setStrongPoints(scored.stream()
                .sorted(Comparator.comparing(LearningReportVO.PointScoreVO::getMasteryLevel).reversed())
                .limit(TOP_POINT_SIZE).toList());
        report.setWeakPoints(scored.stream()
                .sorted(Comparator.comparing(LearningReportVO.PointScoreVO::getMasteryLevel))
                .limit(TOP_POINT_SIZE).toList());

        // 雷达：按主题分类聚合掌握度均值
        Map<Long, List<Integer>> byCategory = new HashMap<>();
        for (UserKnowledgeMastery mastery : masteries) {
            KnowledgePoint point = pointMap.get(mastery.getKnowledgePointId());
            if (point == null || point.getCategoryId() == null || mastery.getMasteryLevel() == null) {
                continue;
            }
            byCategory.computeIfAbsent(point.getCategoryId(), k -> new ArrayList<>()).add(mastery.getMasteryLevel());
        }
        if (byCategory.isEmpty()) {
            return;
        }
        Map<Long, String> categoryNames = categoryMapper.selectBatchIds(byCategory.keySet()).stream()
                .collect(Collectors.toMap(KnowledgeCategory::getId, KnowledgeCategory::getName, (a, b) -> a));

        List<LearningReportVO.RadarItemVO> radar = byCategory.entrySet().stream()
                // 样本多的维度更可信，优先进入雷达
                .sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
                .limit(RADAR_MAX_DIM)
                .map(entry -> {
                    LearningReportVO.RadarItemVO item = new LearningReportVO.RadarItemVO();
                    item.setName(categoryNames.getOrDefault(entry.getKey(), "未命名主题"));
                    item.setValue((int) Math.round(entry.getValue().stream()
                            .mapToInt(Integer::intValue).average().orElse(0)));
                    item.setPointCount(entry.getValue().size());
                    return item;
                }).toList();
        report.setRadar(radar);
    }

    /**
     * 时长口径：study_session 记的是停留时长、learning_record 记的是单次行为时长，
     * 两者都可能缺失，取较大者作为估计，避免只用一路时统计长期为 0
     */
    private void fillDuration(LearningReportVO report, Long userId, List<LearningRecord> records) {
        long recordSeconds = records.stream()
                .map(LearningRecord::getDuration).filter(d -> d != null && d > 0)
                .mapToLong(Integer::longValue).sum();

        long sessionSeconds = studySessionMapper.selectList(new QueryWrapper<StudySession>()
                        .eq("user_id", userId)).stream()
                .map(StudySession::getDuration).filter(d -> d != null && d > 0)
                .mapToLong(Integer::longValue).sum();

        report.getStats().setTotalDurationMin((int) (Math.max(recordSeconds, sessionSeconds) / 60));
    }

    private void fillWrongAndPath(LearningReportVO report, Long userId) {
        LearningReportVO.StatsVO stats = report.getStats();
        stats.setWrongUnmasteredCount(Math.toIntExact(wrongQuestionMapper.selectCount(
                new QueryWrapper<WrongQuestion>().eq("user_id", userId).eq("mastery_status", 0))));

        LearningPath path = learningPathMapper.selectOne(new QueryWrapper<LearningPath>()
                .eq("user_id", userId).eq("status", "active").orderByDesc("id").last("LIMIT 1"));
        if (path != null) {
            stats.setActivePathName(path.getName());
            stats.setActivePathProgress(path.getProgress() == null ? 0 : path.getProgress());
        }
    }

    // ==================== AI 总结 ====================

    private String buildSummaryPrompt(LearningReportVO report) {
        LearningReportVO.StatsVO stats = report.getStats();
        StringBuilder prompt = new StringBuilder();

        prompt.append("你是一位编程学习教练，下面是一名学生最近的学习数据快照。")
                .append("请基于这些数据写一份阶段性学习报告，只谈数据支持得住的结论，不要编造未提供的信息。\n\n");

        prompt.append("【学习节奏】\n")
                .append("- 有学习行为的天数：").append(stats.getStudyDays()).append(" 天\n")
                .append("- 当前连续学习：").append(stats.getCurrentStreak())
                .append(" 天，历史最长连续：").append(stats.getMaxStreak()).append(" 天\n")
                .append("- 累计学习时长：").append(stats.getTotalDurationMin()).append(" 分钟\n");
        if (!report.getBehaviorDistribution().isEmpty()) {
            prompt.append("- 学习行为分布：").append(report.getBehaviorDistribution().stream()
                    .map(item -> item.getName() + " " + item.getValue() + " 次")
                    .collect(Collectors.joining("、"))).append('\n');
        }

        prompt.append("\n【编程实战】\n")
                .append("- 提交 ").append(stats.getSubmitCount()).append(" 次，通过 ")
                .append(stats.getAcceptedCount()).append(" 次，通过率 ").append(stats.getAcceptRate()).append("%\n")
                .append("- 解出不同题目：").append(stats.getSolvedProblemCount()).append(" 道\n")
                .append("- 错题本未掌握：").append(stats.getWrongUnmasteredCount()).append(" 题\n");
        if (!report.getDifficultyStats().isEmpty()) {
            prompt.append("- 难度分布：").append(report.getDifficultyStats().stream()
                    .map(item -> item.getDifficulty() + " 提交" + item.getSubmitCount()
                            + "/通过" + item.getAcceptedCount())
                    .collect(Collectors.joining("、"))).append('\n');
        }

        prompt.append("\n【知识掌握】\n")
                .append("- 已测知识点 ").append(stats.getTestedPointCount()).append(" 个，其中达标（≥70）")
                .append(stats.getMasteredPointCount()).append(" 个，平均掌握度 ")
                .append(stats.getAvgMastery()).append(" 分\n");
        if (!report.getRadar().isEmpty()) {
            prompt.append("- 各主题掌握度：").append(report.getRadar().stream()
                    .map(item -> item.getName() + " " + item.getValue() + " 分")
                    .collect(Collectors.joining("、"))).append('\n');
        }
        if (!report.getWeakPoints().isEmpty()) {
            prompt.append("- 最薄弱的知识点：").append(report.getWeakPoints().stream()
                    .map(item -> item.getName() + "(" + item.getMasteryLevel() + ")")
                    .collect(Collectors.joining("、"))).append('\n');
        }
        if (!report.getStrongPoints().isEmpty()) {
            prompt.append("- 掌握最好的知识点：").append(report.getStrongPoints().stream()
                    .map(item -> item.getName() + "(" + item.getMasteryLevel() + ")")
                    .collect(Collectors.joining("、"))).append('\n');
        }
        if (StringUtils.isNotBlank(stats.getActivePathName())) {
            prompt.append("- 进行中的学习路线：").append(stats.getActivePathName())
                    .append("，进度 ").append(stats.getActivePathProgress()).append("%\n");
        }

        prompt.append("""

                请输出 Markdown，包含四个二级标题：
                ## 这一阶段你做得好的地方
                ## 数据里暴露的问题
                ## 下一步的具体建议
                ## 接下来一周的行动清单

                要求：结论要指名道姓地引用上面的数字；建议必须可执行（说清练什么、练多少、按什么顺序）；
                行动清单用 checkbox 列表，控制在 5 条以内。语气像教练而不是报表，全文不超过 700 字。""");
        return prompt.toString();
    }

    private void saveSummary(Long userId, String content) {
        if (StringUtils.isBlank(content)) {
            return;
        }
        try {
            AiAnalysisRecord record = new AiAnalysisRecord();
            record.setUserId(userId);
            // report 类型没有具体题目，target_id 复用为 user_id，problem_id 留空
            record.setTargetType("report");
            record.setTargetId(userId);
            record.setAnalysisContent(content);
            record.setModel(modelName);
            analysisRecordMapper.insert(record);
        } catch (Exception e) {
            log.warn("学习报告存档失败, userId: {}", userId, e);
        }
    }
}
