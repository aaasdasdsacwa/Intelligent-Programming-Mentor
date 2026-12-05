package com.tutor.smart.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.vo.ThemeResultVO;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.service.AiJudgeService;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 判分与评价服务实现类
 * 简答判分与能力摘要均带 15s 超时与四级降级链，AI 失败永不中断测评流程
 */
@Service
@Slf4j
public class AiJudgeServiceImpl implements AiJudgeService {

    private static final String GRADING_SYSTEM_PROMPT =
            "你是一名严谨的 Java 编程教师，负责给学生的简答题评分。必须严格遵守：\n" +
            "1. 只输出一个 JSON 对象，格式：{\"score\": <0到100的整数>, \"reason\": \"<不超过50字的评分理由>\"}\n" +
            "2. 评分标准：答出全部要点 90-100 分；答出大部分要点 70-89 分；答出部分要点 40-69 分；仅沾边 10-39 分；完全无关或空白 0 分。\n" +
            "3. 除 JSON 外禁止输出任何文字、注释、Markdown 代码块。";

    private static final String SUMMARY_SYSTEM_PROMPT =
            "你是编程学习导师，请根据学生能力测评数据，用 150-200 字给出能力评价与针对性学习建议，语气鼓励、具体、可执行。直接输出正文，不要输出任何其他格式。";

    private static final Pattern SCORE_PATTERN = Pattern.compile("\"score\"\\s*:\\s*(\\d{1,3})");

    @Autowired
    private ChatLanguageModel chatModel;

    @Override
    public JudgeResult judgeShortAnswer(AssessmentQuestion question, String studentAnswer) {
        if (StringUtils.isBlank(studentAnswer)) {
            return new JudgeResult(0, "未作答");
        }

        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                List<ChatMessage> messages = List.of(
                        SystemMessage.from(GRADING_SYSTEM_PROMPT),
                        UserMessage.from(buildGradingUserPrompt(question, studentAnswer))
                );
                return chatModel.generate(messages).content().text();
            });
            String raw = future.get(15, TimeUnit.SECONDS);

            Integer score = parseScore(raw);
            if (score != null) {
                return new JudgeResult(clamp(score), extractReason(raw));
            }
            log.warn("简答 AI 判分返回格式异常，降级关键词匹配, raw: {}", StringUtils.abbreviate(raw, 200));
        } catch (Exception e) {
            log.warn("简答 AI 判分失败，降级关键词匹配: {}", e.getMessage());
        }
        return keywordFallback(question, studentAnswer);
    }

    @Override
    public JudgeResult judgeShortAnswerLocal(AssessmentQuestion question, String studentAnswer) {
        if (StringUtils.isBlank(studentAnswer)) {
            return new JudgeResult(0, "未作答");
        }
        return keywordFallback(question, studentAnswer);
    }

    @Override
    public String generateSummary(UserProfileVO profile, List<ThemeResultVO> themeResults, Integer totalScore) {
        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                List<ChatMessage> messages = List.of(
                        SystemMessage.from(SUMMARY_SYSTEM_PROMPT),
                        UserMessage.from(buildSummaryUserPrompt(profile, themeResults, totalScore))
                );
                return chatModel.generate(messages).content().text();
            });
            String summary = future.get(15, TimeUnit.SECONDS);
            if (StringUtils.isNotBlank(summary)) {
                return summary.trim();
            }
        } catch (Exception e) {
            log.warn("AI 生成能力摘要失败，降级模板文案: {}", e.getMessage());
        }
        return buildFallbackSummary(themeResults, totalScore);
    }

    // ==================== 私有方法 ====================

    private String buildGradingUserPrompt(AssessmentQuestion question, String studentAnswer) {
        return "【题目】" + question.getStem() + "\n" +
                "【参考答案要点】" + question.getCorrectAnswer() + "\n" +
                "【学生答案】" + studentAnswer + "\n" +
                "请评分。";
    }

    private String buildSummaryUserPrompt(UserProfileVO profile, List<ThemeResultVO> themeResults, Integer totalScore) {
        StringBuilder sb = new StringBuilder();
        sb.append("【学生自评信息】");
        if (profile != null) {
            sb.append("当前水平: ").append(profile.getCurrentLevel())
              .append("，目标方向: ").append(profile.getTargetDirection())
              .append("，学习目标: ").append(profile.getLearningGoal());
        } else {
            sb.append("未知");
        }
        sb.append("\n【测评总分】").append(totalScore).append(" 分\n");
        sb.append("【各主题掌握度】");
        for (ThemeResultVO t : themeResults) {
            sb.append(t.getName()).append(" ").append(t.getMastery()).append(" 分；");
        }
        sb.append("\n请给出能力评价与学习建议。");
        return sb.toString();
    }

    /**
     * 降级模板文案：总分 + 最强/最弱主题填空
     */
    private String buildFallbackSummary(List<ThemeResultVO> themeResults, Integer totalScore) {
        ThemeResultVO best = null;
        ThemeResultVO worst = null;
        for (ThemeResultVO t : themeResults) {
            if (best == null || t.getMastery() > best.getMastery()) {
                best = t;
            }
            if (worst == null || t.getMastery() < worst.getMastery()) {
                worst = t;
            }
        }
        String bestName = best == null ? "未知" : best.getName();
        String bestScore = best == null ? "0" : String.valueOf(best.getMastery());
        String worstName = worst == null ? "未知" : worst.getName();
        String worstScore = worst == null ? "0" : String.valueOf(worst.getMastery());
        return "你的初始能力测评总分为 " + totalScore + " 分。掌握最好的模块是 " + bestName +
                "（" + bestScore + " 分），相对薄弱的是 " + worstName + "（" + worstScore +
                " 分）。建议优先巩固 " + worstName + " 相关基础，再结合系统为你定制的能力画像循序渐进地学习。";
    }

    /**
     * 解析 AI 返回 JSON 中的 score，解析失败返回 null（进入下一级降级）
     */
    private Integer parseScore(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        try {
            JSONObject obj = JSONUtil.parseObj(raw);
            Integer score = obj.getInt("score");
            if (score != null) {
                return score;
            }
        } catch (Exception ignored) {
            // 非 JSON，尝试正则兜底
        }
        Matcher matcher = SCORE_PATTERN.matcher(raw);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String extractReason(String raw) {
        try {
            JSONObject obj = JSONUtil.parseObj(raw);
            String reason = obj.getStr("reason");
            if (StringUtils.isNotBlank(reason)) {
                return reason;
            }
        } catch (Exception ignored) {
            // 忽略
        }
        return "AI 评分";
    }

    private int clamp(int score) {
        return Math.max(0, Math.min(100, score));
    }

    /**
     * 关键词匹配降级判分：按参考答案要点关键词命中比例给分，有作答保底 15 分
     */
    private JudgeResult keywordFallback(AssessmentQuestion question, String studentAnswer) {
        String kwsStr = question.getReferenceKeywords();
        JudgeResult result = new JudgeResult();
        if (StringUtils.isNotBlank(kwsStr)) {
            String[] kws = kwsStr.split("[;；,，、\\s]+");
            long validCount = Arrays.stream(kws).filter(k -> k.length() >= 2).count();
            long hitCount = Arrays.stream(kws).filter(k -> k.length() >= 2 && studentAnswer.contains(k)).count();
            if (validCount > 0 && hitCount > 0) {
                result.setScore((int) Math.min(95, Math.round(100.0 * hitCount / validCount)));
            } else {
                result.setScore(15);
            }
        } else {
            result.setScore(15);
        }
        result.setReason("关键词匹配评分（AI 暂不可用）");
        return result;
    }
}
