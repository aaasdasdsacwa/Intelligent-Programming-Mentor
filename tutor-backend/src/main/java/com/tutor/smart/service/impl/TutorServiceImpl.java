package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.common.SseUtils;
import com.tutor.smart.mapper.AiChatSessionMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.mapper.UserMapper;
import com.tutor.smart.mapper.UserProfileMapper;
import com.tutor.smart.mapper.WrongQuestionMapper;
import com.tutor.smart.model.dto.HintRequest;
import com.tutor.smart.model.dto.TutorChatRequest;
import com.tutor.smart.model.entity.AiChatSession;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.User;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.entity.UserProfile;
import com.tutor.smart.model.entity.WrongQuestion;
import com.tutor.smart.model.vo.ChatMessageVO;
import com.tutor.smart.model.vo.HintVO;
import com.tutor.smart.model.vo.TutorContextVO;
import com.tutor.smart.service.AiChatService;
import com.tutor.smart.service.ProblemService;
import com.tutor.smart.service.TutorService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.StreamingResponseHandler;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.chat.StreamingChatLanguageModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * AI 导师服务实现类（阶段6：学情驱动的三模式对话 + 渐进式提示）
 */
@Service
@Slf4j
public class TutorServiceImpl implements TutorService {

    /** 薄弱点阈值（与推荐练习、强化训练保持一致） */
    private static final int WEAK_MASTERY_THRESHOLD = 40;

    /** 学情档案中最多列出的薄弱点数量 */
    private static final int WEAK_POINT_LIMIT = 8;

    /** 提示会话的 tutor_mode 取值（与三种对话模式区分开） */
    private static final String MODE_HINT = "hint";

    /** 流式对话超时（导师回答较长，放宽到 3 分钟） */
    private static final long STREAM_TIMEOUT = 180_000L;

    private static final Map<Integer, String> HINT_LEVEL_NAMES = Map.of(
            1, "方向提示",
            2, "思路提示",
            3, "关键实现提示");

    @Autowired
    private ChatLanguageModel chatModel;

    @Autowired
    private StreamingChatLanguageModel streamingChatModel;

    @Autowired
    private AiChatService aiChatService;

    @Autowired
    private AiChatSessionMapper sessionMapper;

    @Autowired
    private ProblemService problemService;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private UserProfileMapper userProfileMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private ProblemKnowledgeMapper problemKnowledgeMapper;

    @Autowired
    private WrongQuestionMapper wrongQuestionMapper;

    // ==================== 学情上下文 ====================

    @Override
    public TutorContextVO getContext(Long userId) {
        TutorContextVO vo = new TutorContextVO();

        User user = userMapper.selectById(userId);
        vo.setNickname(user == null ? null : user.getNickname());

        UserProfile profile = userProfileMapper.selectOne(
                new QueryWrapper<UserProfile>().eq("user_id", userId).last("LIMIT 1"));
        if (profile != null) {
            vo.setTargetDirection(profile.getTargetDirection());
            vo.setCurrentLevel(profile.getCurrentLevel());
            vo.setPreferredLanguage(profile.getPreferredLanguage());
        }

        List<UserKnowledgeMastery> masteryRows = masteryMapper.selectList(
                new QueryWrapper<UserKnowledgeMastery>().eq("user_id", userId));
        vo.setHasAssessment(!masteryRows.isEmpty());
        vo.setPointCount(masteryRows.size());
        vo.setAverageMastery(masteryRows.isEmpty() ? 0 : (int) Math.round(masteryRows.stream()
                .mapToInt(row -> row.getMasteryLevel() == null ? 0 : row.getMasteryLevel()).average().orElse(0)));

        List<UserKnowledgeMastery> weakRows = masteryRows.stream()
                .filter(row -> row.getMasteryLevel() != null && row.getMasteryLevel() < WEAK_MASTERY_THRESHOLD)
                .sorted((a, b) -> Integer.compare(a.getMasteryLevel(), b.getMasteryLevel()))
                .limit(WEAK_POINT_LIMIT)
                .toList();
        if (!weakRows.isEmpty()) {
            Map<Long, KnowledgePoint> pointMap = loadPoints(weakRows.stream()
                    .map(UserKnowledgeMastery::getKnowledgePointId).distinct().toList());
            for (UserKnowledgeMastery row : weakRows) {
                KnowledgePoint point = pointMap.get(row.getKnowledgePointId());
                if (point == null) {
                    continue;
                }
                TutorContextVO.WeakPoint weak = new TutorContextVO.WeakPoint();
                weak.setPointId(point.getId());
                weak.setName(point.getName());
                weak.setMasteryLevel(row.getMasteryLevel());
                vo.getWeakPoints().add(weak);
            }
        }

        vo.setWrongUnmasteredCount(Math.toIntExact(wrongQuestionMapper.selectCount(
                new QueryWrapper<WrongQuestion>().eq("user_id", userId).eq("mastery_status", 0))));
        return vo;
    }

    // ==================== 三模式流式对话 ====================

    @Override
    public SseEmitter chatStream(Long userId, TutorChatRequest chatRequest) {
        String question = chatRequest == null ? null : chatRequest.getMessage();
        if (StringUtils.isBlank(question)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "提问内容不能为空");
        }
        String mode = normalizeMode(chatRequest.getMode());

        AiChatSession session = aiChatService.getOrCreateSession(userId, chatRequest.getSessionId(),
                AiChatService.TYPE_TUTOR, mode, chatRequest.getProblemId(), chatRequest.getKnowledgePointId(), question);

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(SystemMessage.from(buildSystemPrompt(userId, mode, session)));
        messages.addAll(aiChatService.loadContext(session.getId()));
        messages.add(UserMessage.from(question));

        // 提问先落库：即使模型中途断流，学生的问题也不会丢
        aiChatService.appendMessage(session.getId(), "user", question, null, null);

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT);
        StringBuilder answerBuffer = new StringBuilder();
        Long sessionId = session.getId();

        try {
            // 开头先把会话 id 告诉前端，断流时也能续接上下文
            SseUtils.sendEvent(emitter, "session", Map.of("sessionId", sessionId, "mode", mode));
        } catch (Exception e) {
            log.warn("导师会话握手事件发送失败, sessionId: {}", sessionId, e);
        }

        streamingChatModel.generate(messages, new StreamingResponseHandler<AiMessage>() {
            @Override
            public void onNext(String token) {
                answerBuffer.append(token);
                try {
                    SseUtils.sendToken(emitter, token);
                } catch (Exception e) {
                    log.warn("导师流式推送失败, sessionId: {}", sessionId, e);
                }
            }

            @Override
            public void onComplete(Response<AiMessage> response) {
                Integer tokenUsage = response != null && response.tokenUsage() != null
                        ? response.tokenUsage().totalTokenCount() : null;
                aiChatService.appendMessage(sessionId, "assistant", answerBuffer.toString(), tokenUsage, null);
                try {
                    SseUtils.sendEvent(emitter, "complete", Map.of("sessionId", sessionId));
                    emitter.complete();
                } catch (Exception e) {
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(Throwable error) {
                log.error("AI 导师流式生成异常, sessionId: {}", sessionId, error);
                // 已生成的半截回答照样入库，学生刷新后仍看得到
                if (answerBuffer.length() > 0) {
                    aiChatService.appendMessage(sessionId, "assistant", answerBuffer.toString(), null, null);
                }
                try {
                    SseUtils.sendEvent(emitter, "error", Map.of("message", "AI 导师服务异常，请稍后再试"));
                } catch (Exception e) {
                    log.error("导师错误事件发送失败", e);
                }
                emitter.completeWithError(error);
            }
        });

        return emitter;
    }

    // ==================== 渐进式提示 ====================

    @Override
    public HintVO nextHint(Long userId, HintRequest hintRequest) {
        if (hintRequest == null || hintRequest.getProblemId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "题目 id 不能为空");
        }
        Problem problem = problemService.getById(hintRequest.getProblemId());
        if (problem == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "关联题目不存在");
        }

        AiChatSession session = findOrCreateHintSession(userId, problem);
        int issued = aiChatService.countHints(session.getId());
        if (issued >= MAX_HINT_LEVEL) {
            // 提示到顶：直接回历史，不再调大模型，收尾引导文案由前端给
            return buildHintVO(userId, problem, session, MAX_HINT_LEVEL);
        }

        int level = issued + 1;
        List<KnowledgePoint> points = listProblemPoints(problem.getId());
        String prompt = buildHintPrompt(userId, problem, points, hintRequest, level);

        String content;
        try {
            Response<AiMessage> response = chatModel.generate(List.of(
                    SystemMessage.from("你是一位坚持启发式教学的编程导师，提供分层递进的解题提示。"
                            + "你必须严格停留在被要求的提示层级，绝不越级给出完整题解。"),
                    UserMessage.from(prompt)));
            content = response.content().text();
        } catch (Exception e) {
            log.error("渐进式提示生成失败, userId: {}, problemId: {}", userId, problem.getId(), e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "提示生成失败，请稍后再试");
        }

        // 学生的提示请求也入库，保证上下文里能看到"他问了第几次"
        aiChatService.appendMessage(session.getId(), "user", "请给我第 " + level + " 级提示", null, null);
        aiChatService.appendMessage(session.getId(), "assistant", content, null, level);

        HintVO vo = buildHintVO(userId, problem, session, level);
        vo.setContent(content);
        return vo;
    }

    @Override
    public HintVO getHintHistory(Long userId, Long problemId) {
        if (problemId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "题目 id 不能为空");
        }
        Problem problem = problemService.getById(problemId);
        if (problem == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "关联题目不存在");
        }
        AiChatSession session = findHintSession(userId, problemId);
        if (session == null) {
            // 还没要过提示：只返回这题考察哪些知识点，不消耗层级
            HintVO vo = new HintVO();
            vo.setLevel(0);
            vo.setMaxLevel(MAX_HINT_LEVEL);
            vo.setHasMore(true);
            vo.setExhausted(false);
            vo.setPointNames(listProblemPoints(problemId).stream().map(KnowledgePoint::getName).toList());
            return vo;
        }
        return buildHintVO(userId, problem, session, aiChatService.countHints(session.getId()));
    }

    @Override
    public void resetHint(Long userId, Long problemId) {
        AiChatSession session = findHintSession(userId, problemId);
        if (session != null) {
            aiChatService.deleteSession(userId, session.getId());
        }
    }

    // ==================== Prompt 组装 ====================

    private String buildSystemPrompt(Long userId, String mode, AiChatSession session) {
        StringBuilder prompt = new StringBuilder(modeInstruction(mode));
        prompt.append("\n\n").append(buildLearnerProfileBlock(getContext(userId)));

        if (session.getProblemId() != null) {
            Problem problem = problemService.getById(session.getProblemId());
            if (problem != null) {
                prompt.append("\n\n【学生当前正在做的题目】\n")
                        .append("标题：").append(problem.getTitle()).append('\n')
                        .append("描述：").append(problem.getDescription()).append('\n')
                        .append("输入样例：").append(problem.getInputCase()).append('\n')
                        .append("输出样例：").append(problem.getOutputCase());
            }
        }
        if (session.getKnowledgePointId() != null) {
            KnowledgePoint point = pointMapper.selectById(session.getKnowledgePointId());
            if (point != null) {
                prompt.append("\n\n【本次围绕的知识点】").append(point.getName());
                if (StringUtils.isNotBlank(point.getDescription())) {
                    prompt.append("：").append(point.getDescription());
                }
            }
        }
        return prompt.toString();
    }

    private String modeInstruction(String mode) {
        return switch (mode) {
            case MODE_EXPLAIN -> """
                    你是一位讲解型编程导师，负责把学生问到的概念讲透。请按这个结构回答：
                    1. 一句话定义；
                    2. 它解决了什么问题（为什么需要它）；
                    3. 一个最小可运行示例，优先使用学生的偏好语言；
                    4. 2-3 条常见误区；
                    5. 一句话总结。
                    对学生的薄弱知识点讲得更基础、铺垫更足；对已掌握的点可以跳过基础介绍直接讲深。
                    使用 Markdown 排版，代码块标明语言。""";
            case MODE_CHALLENGE -> """
                    你是一位出题型编程导师，用提问检验学生是否真的掌握。规则：
                    1. 每轮只出 1 道小题（概念辨析或十行以内的代码题），优先针对学生的薄弱知识点；
                    2. 出完题就停下等学生作答，绝对不要自问自答；
                    3. 学生作答后，先明确判对错，再讲清楚为什么，最后根据表现调整难度出下一题；
                    4. 答错时不要打击，指出是哪一步的理解偏差。
                    使用 Markdown 排版。""";
            default -> """
                    你是一位践行苏格拉底式教学的编程导师。核心纪律：**绝对不要直接给出完整答案或可直接提交的代码**。
                    每次回答请这样组织：
                    1. 先用一句话复述你对学生问题的理解，确认没有跑偏；
                    2. 提出 1-2 个引导性问题，把学生的注意力推到真正的关键点上；
                    3. 给出可以自己动手验证的检验方法（打印什么、试哪个边界输入）；
                    4. 只有当学生已经连续追问且仍然卡住时，才给出关键的一小步（伪代码或一行提示），并说明这一步为什么成立。
                    语气具体、鼓励，不说"你可以再想想"这类空话。使用 Markdown 排版。""";
        };
    }

    /**
     * 学情档案：导师页侧栏展示的数据与注入 Prompt 的是同一份，避免"界面说的"和"AI 看到的"不一致
     */
    private String buildLearnerProfileBlock(TutorContextVO context) {
        StringBuilder block = new StringBuilder("【学生学情档案】\n");
        block.append("- 目标方向：").append(defaultText(context.getTargetDirection(), "未填写")).append('\n');
        block.append("- 自评水平：").append(defaultText(context.getCurrentLevel(), "未填写")).append('\n');
        block.append("- 偏好语言：").append(defaultText(context.getPreferredLanguage(), "未填写")).append('\n');

        if (Boolean.TRUE.equals(context.getHasAssessment())) {
            block.append("- 已覆盖知识点：").append(context.getPointCount())
                    .append(" 个，平均掌握度 ").append(context.getAverageMastery()).append(" 分\n");
            if (context.getWeakPoints().isEmpty()) {
                block.append("- 薄弱知识点：暂无（掌握度均不低于 ").append(WEAK_MASTERY_THRESHOLD).append(" 分）\n");
            } else {
                block.append("- 薄弱知识点：").append(context.getWeakPoints().stream()
                        .map(weak -> weak.getName() + "(" + weak.getMasteryLevel() + "分)")
                        .collect(Collectors.joining("、"))).append('\n');
            }
            block.append("- 未掌握错题：").append(context.getWrongUnmasteredCount()).append(" 道\n");
            block.append("请依据这份学情调整讲解深度、举例语言和难度，必要时主动点名他的薄弱知识点。");
        } else {
            block.append("- 掌握度数据：该学生尚未完成能力测评，暂无掌握度数据\n");
            block.append("请按初学者处理，并在合适的时机建议他去「能力中心 → 能力评估」完成一次测评，以便获得更准的个性化指导。");
        }
        return block.toString();
    }

    private String buildHintPrompt(Long userId, Problem problem, List<KnowledgePoint> points,
                                   HintRequest hintRequest, int level) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("请为学生生成【第 ").append(level).append(" 级 / 共 ").append(MAX_HINT_LEVEL)
                .append(" 级】的解题提示。\n\n");

        prompt.append("【题目】").append(problem.getTitle()).append('\n')
                .append(problem.getDescription()).append('\n')
                .append("输入样例：").append(problem.getInputCase()).append('\n')
                .append("输出样例：").append(problem.getOutputCase()).append("\n\n");

        if (!points.isEmpty()) {
            Map<Long, Integer> masteryMap = loadMastery(userId,
                    points.stream().map(KnowledgePoint::getId).toList());
            prompt.append("【本题考察的知识点与该生掌握度】\n");
            for (KnowledgePoint point : points) {
                prompt.append("- ").append(point.getName()).append("：")
                        .append(masteryMap.containsKey(point.getId())
                                ? masteryMap.get(point.getId()) + " 分" : "暂无数据").append('\n');
            }
            prompt.append('\n');
        }

        if (StringUtils.isNotBlank(hintRequest.getCode())) {
            prompt.append("【学生当前的代码】\n```")
                    .append(defaultText(hintRequest.getLanguage(), "")).append('\n')
                    .append(hintRequest.getCode()).append("\n```\n\n");
        }
        if (StringUtils.isNotBlank(hintRequest.getErrorMsg())) {
            prompt.append("【当前报错 / 判题信息】\n").append(hintRequest.getErrorMsg()).append("\n\n");
        }

        prompt.append("【本级提示的边界，请严格遵守】\n").append(hintLevelInstruction(level)).append('\n');
        prompt.append("\n输出要求：150 字以内，直接给提示正文，不要复述题目，也不要加上层级标题。");
        return prompt.toString();
    }

    private String hintLevelInstruction(int level) {
        return switch (level) {
            case 1 -> """
                    只点明这道题在考什么、应该从哪个角度切入，以及一个值得先想清楚的关键问题。
                    不要给解题步骤，不要给任何代码，不要暗示具体的数据结构选型。""";
            case 2 -> """
                    把解题思路拆成 3-4 个步骤讲清楚，可以点明该用什么数据结构或算法思想，
                    并指出学生现有代码（若有）偏在哪一步。仍然不要写出任何可运行代码。""";
            default -> """
                    可以给出最关键的那一小段实现（伪代码或 5 行以内的代码片段）和边界条件提醒，
                    但绝对不要给出完整的、可以直接提交通过的题解，剩余部分留给学生自己补完。""";
        };
    }

    // ==================== 内部工具 ====================

    private HintVO buildHintVO(Long userId, Problem problem, AiChatSession session, int level) {
        HintVO vo = new HintVO();
        vo.setLevel(level);
        vo.setMaxLevel(MAX_HINT_LEVEL);
        vo.setLevelName(HINT_LEVEL_NAMES.get(level));
        vo.setSessionId(session.getId());
        vo.setHasMore(level < MAX_HINT_LEVEL);
        vo.setExhausted(level >= MAX_HINT_LEVEL);
        vo.setPointNames(listProblemPoints(problem.getId()).stream().map(KnowledgePoint::getName).toList());
        vo.setHistory(aiChatService.listMessages(userId, session.getId()).stream()
                .filter(msg -> msg.getHintLevel() != null)
                .collect(Collectors.toList()));
        return vo;
    }

    /**
     * 提示会话按 (用户, 题目) 唯一：换题即换会话，层级天然隔离
     */
    private AiChatSession findHintSession(Long userId, Long problemId) {
        QueryWrapper<AiChatSession> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId)
                .eq("session_type", AiChatService.TYPE_TUTOR)
                .eq("tutor_mode", MODE_HINT)
                .eq("problem_id", problemId)
                .orderByDesc("id")
                .last("LIMIT 1");
        return sessionMapper.selectOne(wrapper);
    }

    private AiChatSession findOrCreateHintSession(Long userId, Problem problem) {
        AiChatSession session = findHintSession(userId, problem.getId());
        if (session != null) {
            return session;
        }
        return aiChatService.getOrCreateSession(userId, null, AiChatService.TYPE_TUTOR, MODE_HINT,
                problem.getId(), null, "解题提示：" + problem.getTitle());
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

    private Map<Long, KnowledgePoint> loadPoints(List<Long> pointIds) {
        if (pointIds.isEmpty()) {
            return Map.of();
        }
        return pointMapper.selectBatchIds(pointIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));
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

    private String normalizeMode(String mode) {
        if (MODE_EXPLAIN.equals(mode) || MODE_CHALLENGE.equals(mode)) {
            return mode;
        }
        return MODE_GUIDE;
    }

    private String defaultText(String value, String fallback) {
        return StringUtils.isBlank(value) ? fallback : value;
    }
}
