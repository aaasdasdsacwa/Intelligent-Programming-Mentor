package com.tutor.smart.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.AssessmentMapper;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.mapper.AssessmentRecordMapper;
import com.tutor.smart.mapper.UserProfileMapper;
import com.tutor.smart.mapper.UserSkillProfileMapper;
import com.tutor.smart.model.dto.AssessmentAnswerItem;
import com.tutor.smart.model.dto.AssessmentSubmitRequest;
import com.tutor.smart.model.entity.Assessment;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.entity.AssessmentRecord;
import com.tutor.smart.model.entity.LearningPath;
import com.tutor.smart.model.entity.UserProfile;
import com.tutor.smart.model.entity.UserSkillProfile;
import com.tutor.smart.model.enums.AssessmentLanguage;
import com.tutor.smart.model.vo.AssessmentQuestionVO;
import com.tutor.smart.model.vo.AssessmentResultVO;
import com.tutor.smart.model.vo.AssessmentStartVO;
import com.tutor.smart.model.vo.AssessmentStatusVO;
import com.tutor.smart.model.vo.AssessmentSubmitVO;
import com.tutor.smart.model.vo.ThemeResultVO;
import com.tutor.smart.model.vo.UserProfileVO;
import com.tutor.smart.service.AiJudgeService;
import com.tutor.smart.service.AssessmentService;
import com.tutor.smart.service.LearningPathService;
import com.tutor.smart.service.LearningRecordService;
import com.tutor.smart.service.MasteryService;
import com.tutor.smart.service.PathAdjustService;
import com.tutor.smart.service.UserProfileService;
import com.tutor.smart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 能力测评服务实现类
 * 核心：answer_json 渐进追加 + 纯函数推导下一题（自适应难度）+ 掌握度计算 + 能力画像生成
 */
@Service
@Slf4j
public class AssessmentServiceImpl extends ServiceImpl<AssessmentRecordMapper, AssessmentRecord> implements AssessmentService {

    /** 难度权重 */
    private static final Map<String, Integer> DIFFICULTY_WEIGHT = Map.of("easy", 1, "medium", 2, "hard", 3);

    private static final List<String> DIFFICULTY_ORDER = List.of("easy", "medium", "hard");

    @Autowired
    private AssessmentMapper assessmentMapper;

    @Autowired
    private AssessmentQuestionMapper questionMapper;

    @Autowired
    private UserSkillProfileMapper skillProfileMapper;

    @Autowired
    private UserProfileService userProfileService;

    @Autowired
    private UserProfileMapper userProfileMapper;

    @Autowired
    private UserService userService;

    @Autowired
    private MasteryService masteryService;

    @Autowired
    private LearningRecordService learningRecordService;

    @Autowired
    private PathAdjustService pathAdjustService;

    @Autowired
    private LearningPathService learningPathService;

    @Autowired
    private AiJudgeService aiJudgeService;

    // ==================== 对外接口 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AssessmentStartVO start(String requestedLanguage, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();

        // 锁定已存在的画像行，避免同时点击开始创建重复的进行中测评。
        UserProfile profile = userProfileMapper.selectOne(new QueryWrapper<UserProfile>()
                .select("preferred_language", "current_level").eq("user_id", userId).last("FOR UPDATE"));
        if (profile == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请先保存学习设置");
        }

        AssessmentLanguage language = StringUtils.isBlank(requestedLanguage)
                ? AssessmentLanguage.fromPreferredLanguage(profile.getPreferredLanguage())
                : requireLanguage(requestedLanguage);
        QueryWrapper<AssessmentRecord> inProgressWrapper = new QueryWrapper<>();
        inProgressWrapper.eq("user_id", userId).eq("status", 0);
        filterByLanguage(inProgressWrapper, language);
        inProgressWrapper.orderByDesc("id").last("LIMIT 1 FOR UPDATE");
        AssessmentRecord existing = this.baseMapper.selectOne(inProgressWrapper);
        if (existing != null) {
            AssessmentStartVO vo = new AssessmentStartVO();
            vo.setRecordId(existing.getId());
            vo.setAssessmentId(existing.getAssessmentId());
            vo.setTitle(getAssessmentTitle(existing.getAssessmentId()));
            vo.setTotalQuestions(AssessmentLanguage.byTag(existing.getLanguage()).totalQuestions());
            vo.setAnsweredCount(parseAnswers(existing.getAnswerJson()).size());
            vo.setResume(true);
            return vo;
        }

        // 3. 新开记录
        QueryWrapper<Assessment> assessmentWrapper = new QueryWrapper<>();
        assessmentWrapper.eq("type", "initial").eq("status", 1).last("LIMIT 1");
        Assessment assessment = assessmentMapper.selectOne(assessmentWrapper);
        if (assessment == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "测评试卷未配置");
        }

        String startLevel = mapLevelToDifficulty(profile.getCurrentLevel());
        AssessmentRecord record = new AssessmentRecord();
        record.setAssessmentId(assessment.getId());
        record.setUserId(userId);
        record.setStatus(0);
        record.setVersion(0);
        record.setStartLevel(startLevel);
        record.setLanguage(language.getTag());
        record.setAnswerJson(buildAnswerJson(startLevel, new ArrayList<>()));
        boolean saved = this.save(record);
        if (!saved) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "创建测评记录失败");
        }

        AssessmentStartVO vo = new AssessmentStartVO();
        vo.setRecordId(record.getId());
        vo.setAssessmentId(assessment.getId());
        vo.setTitle(assessment.getTitle());
        vo.setTotalQuestions(language.totalQuestions());
        vo.setAnsweredCount(0);
        vo.setResume(false);
        return vo;
    }

    @Override
    public AssessmentQuestionVO getNext(Long recordId, Long userId) {
        AssessmentRecord record = checkAndGetRecord(recordId, userId);
        if (record.getStatus() == 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评已完成");
        }

        List<AssessmentAnswerItem> answers = parseAnswers(record.getAnswerJson());
        AssessmentLanguage language = AssessmentLanguage.byTag(record.getLanguage());
        if (answers.size() >= language.totalQuestions()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评已完成");
        }

        NextTarget target = deriveNextTarget(answers, record.getStartLevel(), language);
        if (target == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评已完成");
        }

        List<Long> answeredIds = answers.stream().map(AssessmentAnswerItem::getQid).toList();
        AssessmentQuestion question = selectQuestion(record, target, answeredIds, answers.size());

        return buildQuestionVO(question, answers, target, language.totalQuestions());
    }

    @Override
    public AssessmentSubmitVO submit(AssessmentSubmitRequest submitRequest, Long userId) {
        if (submitRequest.getRecordId() == null || submitRequest.getQuestionId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数不能为空");
        }

        AssessmentRecord record = checkAndGetRecord(submitRequest.getRecordId(), userId);

        List<AssessmentAnswerItem> answers = parseAnswers(record.getAnswerJson());
        AssessmentLanguage language = AssessmentLanguage.byTag(record.getLanguage());

        // 1. 幂等重放：该题已作答 → 直接返回已存判分（不重复判分、不消耗 AI 配额）
        //    放在完成状态检查之前：最后一题提交后的网络重试也能拿到原始反馈，而不是报"已完成"
        Optional<AssessmentAnswerItem> existing = answers.stream()
                .filter(a -> submitRequest.getQuestionId().equals(a.getQid()))
                .findFirst();
        if (existing.isPresent()) {
            return buildReplayVO(record, answers, existing.get());
        }

        if (record.getStatus() == 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评已完成");
        }

        // 2. 进度校验：提交的题目必须属于当前应答槽位（主题 + 题型 + 未答过）
        NextTarget target = deriveNextTarget(answers, record.getStartLevel(), language);
        if (target == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评已完成");
        }
        AssessmentQuestion submitted = questionMapper.selectById(submitRequest.getQuestionId());
        if (submitted == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        }
        if (!target.theme.getTag().equals(submitted.getTheme()) || !target.type.equals(submitted.getType())) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "题目与当前作答进度不符");
        }

        // 3. 判分
        GradedResult graded = grade(submitted, submitRequest.getAnswer());
        AssessmentAnswerItem item = new AssessmentAnswerItem();
        item.setQid(submitted.getId());
        item.setTheme(submitted.getTheme());
        item.setType(submitted.getType());
        item.setDifficulty(submitted.getDifficulty());
        item.setAnswer(StringUtils.abbreviate(submitRequest.getAnswer(), 1000));
        item.setCorrect(graded.correct);
        item.setScore(graded.score);
        item.setAiReason(graded.aiReason);
        answers.add(item);

        // 4. 完成收尾（最后一题）：掌握度计算 + 能力画像 + AI 摘要
        boolean finished = answers.size() >= language.totalQuestions();
        record.setLanguage(language.getTag());
        if (finished) {
            finishAssessment(record, answers);
        }
        record.setAnswerJson(buildAnswerJson(record.getStartLevel(), answers));

        // 5. 更新（乐观锁，冲突重读重试一次）
        updateRecordWithRetry(record);

        // 6. 返回反馈
        AssessmentSubmitVO vo = new AssessmentSubmitVO();
        vo.setRecordId(record.getId());
        vo.setFinished(finished);
        vo.setCorrect(item.getCorrect());
        vo.setScore(item.getScore());
        vo.setCorrectAnswer(submitted.getCorrectAnswer());
        vo.setAnalysis(submitted.getAnalysis());
        vo.setAiReason(item.getAiReason());
        return vo;
    }

    @Override
    public AssessmentResultVO getResult(Long recordId, String requestedLanguage, Long userId) {
        AssessmentLanguage languageFilter = StringUtils.isBlank(requestedLanguage) ? null : requireLanguage(requestedLanguage);
        AssessmentRecord record;
        if (recordId == null) {
            QueryWrapper<AssessmentRecord> wrapper = new QueryWrapper<>();
            wrapper.eq("user_id", userId).eq("status", 1);
            if (languageFilter != null) {
                filterByLanguage(wrapper, languageFilter);
            }
            wrapper.orderByDesc("update_time", "id").last("LIMIT 1");
            record = this.baseMapper.selectOne(wrapper);
        } else {
            record = checkAndGetRecord(recordId, userId);
        }
        if (record == null || (languageFilter != null && AssessmentLanguage.byTag(record.getLanguage()) != languageFilter)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "暂无测评记录");
        }
        if (record.getStatus() != 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "测评尚未完成");
        }

        List<AssessmentAnswerItem> answers = parseAnswers(record.getAnswerJson());
        AssessmentLanguage language = AssessmentLanguage.byTag(record.getLanguage());
        List<ThemeResultVO> themeResults = calcThemeResults(answers, language);

        AssessmentResultVO vo = new AssessmentResultVO();
        vo.setRecordId(record.getId());
        vo.setTitle(language.getName() + " 能力测评");
        vo.setLanguage(language.getTag());
        vo.setLanguageName(language.getName());
        vo.setTotalScore(record.getScore() != null ? record.getScore() : calcTotalScore(answers));
        vo.setDuration(record.getDuration());
        vo.setFinishedAt(record.getUpdateTime());
        vo.setThemeResults(themeResults);
        vo.setRadar(buildRadar(themeResults));
        vo.setSkills(buildSkills(themeResults));
        vo.setSummary(StringUtils.isNotBlank(record.getSummary())
                ? record.getSummary()
                : buildSummary(themeResults, vo.getTotalScore()));
        vo.setProfile(userProfileService.getProfileVO(userId));
        return vo;
    }

    @Override
    public AssessmentStatusVO getStatus(Long userId) {
        AssessmentStatusVO vo = new AssessmentStatusVO();
        UserProfileVO profile = userProfileService.getProfileVO(userId);
        vo.setHasProfile(profile != null);
        vo.setDefaultLanguage(profile == null ? AssessmentLanguage.JAVA.getTag()
                : AssessmentLanguage.fromPreferredLanguage(profile.getPreferredLanguage()).getTag());

        QueryWrapper<AssessmentRecord> inProgressWrapper = new QueryWrapper<>();
        inProgressWrapper.select("id", "language", "answer_json").eq("user_id", userId).eq("status", 0)
                .orderByDesc("id");
        List<AssessmentRecord> drafts = this.baseMapper.selectList(inProgressWrapper);
        vo.setInProgressRecordId(drafts.isEmpty() ? null : drafts.get(0).getId());
        Map<AssessmentLanguage, AssessmentRecord> draftsByLanguage = latestByLanguage(drafts);

        QueryWrapper<AssessmentRecord> finishedWrapper = new QueryWrapper<>();
        finishedWrapper.select("id", "language").eq("user_id", userId).eq("status", 1)
                .orderByDesc("update_time", "id");
        Map<AssessmentLanguage, AssessmentRecord> resultsByLanguage = latestByLanguage(this.baseMapper.selectList(finishedWrapper));
        vo.setHasFinishedAssessment(!resultsByLanguage.isEmpty());
        vo.setLanguages(Arrays.stream(AssessmentLanguage.values()).map(language -> {
            AssessmentRecord draft = draftsByLanguage.get(language);
            AssessmentRecord result = resultsByLanguage.get(language);
            return new AssessmentStatusVO.LanguageStatus(language.getTag(), language.getName(), language.totalQuestions(),
                    draft == null ? null : draft.getId(),
                    draft == null ? 0 : parseAnswers(draft.getAnswerJson()).size(),
                    result == null ? null : result.getId());
        }).toList());

        QueryWrapper<UserSkillProfile> skillWrapper = new QueryWrapper<>();
        skillWrapper.eq("user_id", userId);
        vo.setHasSkillProfile(skillProfileMapper.selectCount(skillWrapper) > 0);
        return vo;
    }

    private AssessmentLanguage requireLanguage(String value) {
        return AssessmentLanguage.find(value)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAMS_ERROR, "不支持该测评语言"));
    }

    private void filterByLanguage(QueryWrapper<AssessmentRecord> query, AssessmentLanguage language) {
        query.and(scope -> {
            scope.eq("language", language.getTag());
            if (language == AssessmentLanguage.JAVA) {
                scope.or().isNull("language").or().eq("language", "");
            }
        });
    }

    private Map<AssessmentLanguage, AssessmentRecord> latestByLanguage(List<AssessmentRecord> newestFirst) {
        Map<AssessmentLanguage, AssessmentRecord> records = new EnumMap<>(AssessmentLanguage.class);
        for (AssessmentRecord record : newestFirst) {
            records.putIfAbsent(AssessmentLanguage.byTag(record.getLanguage()), record);
        }
        return records;
    }

    // ==================== 自适应状态机 ====================

    /**
     * 推导下一题槽位：语言内主题固定轮换，主题内题型顺序 选择→选择→判断→简答；
     * 选择题第 2 题难度按第 1 题对错 ±1 档
     */
    private NextTarget deriveNextTarget(List<AssessmentAnswerItem> answers, String startLevel, AssessmentLanguage language) {
        for (AssessmentLanguage.Theme theme : language.getThemes()) {
            List<AssessmentAnswerItem> themeAnswers = answers.stream()
                    .filter(a -> theme.getTag().equals(a.getTheme()))
                    .toList();
            if (themeAnswers.size() < AssessmentLanguage.QUESTIONS_PER_THEME) {
                int slot = themeAnswers.size();
                String type = slot < 2 ? "choice" : (slot == 2 ? "judge" : "short_answer");
                String difficulty;
                if ("choice".equals(type)) {
                    if (themeAnswers.isEmpty()) {
                        difficulty = startLevel;
                    } else {
                        AssessmentAnswerItem last = themeAnswers.get(themeAnswers.size() - 1);
                        difficulty = adjustDifficulty(last.getDifficulty(), Boolean.TRUE.equals(last.getCorrect()));
                    }
                } else {
                    difficulty = "medium";
                }
                return new NextTarget(theme, type, difficulty);
            }
        }
        return null;
    }

    /**
     * 选题：目标难度 → 相邻难度 → 同主题同题型任意 → 终极兜底；
     * 按 (recordId, 题位) 确定性取模选一道，保证重复调用 next 幂等返回同一题
     */
    private AssessmentQuestion selectQuestion(AssessmentRecord record, NextTarget target,
                                              List<Long> answeredIds, int slotIndex) {
        String language = AssessmentLanguage.byTag(record.getLanguage()).getTag();
        List<AssessmentQuestion> candidates = queryCandidates(record.getAssessmentId(), language, target, target.difficulty, answeredIds);
        if (candidates.isEmpty()) {
            for (String adj : adjacentDifficulties(target.difficulty)) {
                candidates = queryCandidates(record.getAssessmentId(), language, target, adj, answeredIds);
                if (!candidates.isEmpty()) {
                    break;
                }
            }
        }
        if (candidates.isEmpty()) {
            candidates = queryCandidates(record.getAssessmentId(), language, target, null, answeredIds);
        }
        if (candidates.isEmpty()) {
            // 题库彻底耗尽：允许重复出题，保证永不空指针
            candidates = queryCandidates(record.getAssessmentId(), language, target, null, Collections.emptyList());
        }
        int index = (int) ((record.getId() * 31 + slotIndex * 17L) % candidates.size());
        return candidates.get(index);
    }

    private List<AssessmentQuestion> queryCandidates(Long assessmentId, String language, NextTarget target,
                                                     String difficulty, List<Long> answeredIds) {
        QueryWrapper<AssessmentQuestion> wrapper = new QueryWrapper<>();
        wrapper.eq("assessment_id", assessmentId);
        wrapper.eq("language", language);
        wrapper.eq("theme", target.theme.getTag());
        wrapper.eq("type", target.type);
        if (difficulty != null) {
            wrapper.eq("difficulty", difficulty);
        }
        if (answeredIds != null && !answeredIds.isEmpty()) {
            wrapper.notIn("id", answeredIds);
        }
        wrapper.orderByAsc("id");
        return questionMapper.selectList(wrapper);
    }

    private String adjustDifficulty(String current, boolean correct) {
        int index = DIFFICULTY_ORDER.indexOf(current);
        if (index < 0) {
            index = 1;
        }
        int next = correct ? Math.min(index + 1, 2) : Math.max(index - 1, 0);
        return DIFFICULTY_ORDER.get(next);
    }

    private List<String> adjacentDifficulties(String difficulty) {
        int index = DIFFICULTY_ORDER.indexOf(difficulty);
        if (index < 0) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>();
        if (index > 0) {
            result.add(DIFFICULTY_ORDER.get(index - 1));
        }
        if (index < 2) {
            result.add(DIFFICULTY_ORDER.get(index + 1));
        }
        return result;
    }

    // ==================== 判分与掌握度 ====================

    private GradedResult grade(AssessmentQuestion question, String rawAnswer) {
        String answer = rawAnswer == null ? "" : rawAnswer.trim();
        if ("short_answer".equals(question.getType())) {
            AiJudgeService.JudgeResult judgeResult = aiJudgeService.judgeShortAnswer(question, answer);
            int score = judgeResult.getScore() == null ? 0 : judgeResult.getScore();
            return new GradedResult(score >= 60, score, judgeResult.getReason());
        }
        String normalized = answer.toUpperCase(Locale.ROOT);
        String expected = StringUtils.defaultString(question.getCorrectAnswer()).trim().toUpperCase(Locale.ROOT);
        boolean correct = normalized.equals(expected);
        return new GradedResult(correct, correct ? 100 : 0, null);
    }

    /**
     * 主题掌握度：加权得分/加权总分（easy=1/medium=2/hard=3，简答按 medium 权重折算）
     */
    private ThemeResultVO calcThemeResult(AssessmentLanguage.Theme theme, List<AssessmentAnswerItem> themeAnswers) {
        double earned = 0;
        double total = 0;
        int correctCount = 0;
        for (AssessmentAnswerItem a : themeAnswers) {
            if ("short_answer".equals(a.getType())) {
                earned += (a.getScore() / 100.0) * DIFFICULTY_WEIGHT.get("medium");
                total += DIFFICULTY_WEIGHT.get("medium");
                if (Boolean.TRUE.equals(a.getCorrect())) {
                    correctCount++;
                }
            } else {
                int weight = DIFFICULTY_WEIGHT.getOrDefault(a.getDifficulty(), 2);
                if (Boolean.TRUE.equals(a.getCorrect())) {
                    earned += weight;
                    correctCount++;
                }
                total += weight;
            }
        }
        int mastery = total == 0 ? 0 : (int) Math.round(100.0 * earned / total);
        ThemeResultVO vo = new ThemeResultVO();
        vo.setTag(theme.getTag());
        vo.setName(theme.getName());
        vo.setMastery(mastery);
        vo.setLevel(mastery >= 70 ? "L3" : (mastery >= 40 ? "L2" : "L1"));
        vo.setCorrectCount(correctCount);
        vo.setQuestionCount(themeAnswers.size());
        return vo;
    }

    private List<ThemeResultVO> calcThemeResults(List<AssessmentAnswerItem> answers, AssessmentLanguage language) {
        List<ThemeResultVO> results = new ArrayList<>();
        for (AssessmentLanguage.Theme theme : language.getThemes()) {
            List<AssessmentAnswerItem> themeAnswers = answers.stream()
                    .filter(a -> theme.getTag().equals(a.getTheme()))
                    .toList();
            results.add(calcThemeResult(theme, themeAnswers));
        }
        return results;
    }

    private int calcTotalScore(List<AssessmentAnswerItem> answers) {
        double earned = 0;
        double total = 0;
        for (AssessmentAnswerItem a : answers) {
            if ("short_answer".equals(a.getType())) {
                earned += (a.getScore() / 100.0) * DIFFICULTY_WEIGHT.get("medium");
                total += DIFFICULTY_WEIGHT.get("medium");
            } else {
                int weight = DIFFICULTY_WEIGHT.getOrDefault(a.getDifficulty(), 2);
                if (Boolean.TRUE.equals(a.getCorrect())) {
                    earned += weight;
                }
                total += weight;
            }
        }
        return total == 0 ? 0 : (int) Math.round(100.0 * earned / total);
    }

    /**
     * 最后一题收尾：计算掌握度 → 写能力画像 → 生成 AI 摘要 → 记录完成状态
     */
    private void finishAssessment(AssessmentRecord record, List<AssessmentAnswerItem> answers) {
        AssessmentLanguage language = AssessmentLanguage.byTag(record.getLanguage());
        List<ThemeResultVO> themeResults = calcThemeResults(answers, language);
        int totalScore = calcTotalScore(answers);
        record.setScore(totalScore);
        record.setDuration((int) Duration.between(record.getCreateTime(), LocalDateTime.now()).getSeconds());
        record.setResultJson(JSONUtil.toJsonStr(themeResults));
        record.setStatus(1);

        // 能力画像（skills/radar/summary）
        try {
            UserProfileVO profile = userProfileService.getProfileVO(record.getUserId());
            if (profile != null && AssessmentLanguage.fromPreferredLanguage(profile.getPreferredLanguage()) != language) {
                profile = null;
            }
            record.setSummary(aiJudgeService.generateSummary(profile, themeResults, totalScore));
            QueryWrapper<UserSkillProfile> wrapper = new QueryWrapper<>();
            wrapper.eq("user_id", record.getUserId());
            UserSkillProfile skillProfile = skillProfileMapper.selectOne(wrapper);
            if (skillProfile == null) {
                skillProfile = new UserSkillProfile();
                skillProfile.setUserId(record.getUserId());
            }
            skillProfile.setSkillsJson(JSONUtil.toJsonStr(buildSkills(themeResults)));
            skillProfile.setRadarJson(JSONUtil.toJsonStr(buildRadar(themeResults)));
            skillProfile.setSummary(record.getSummary());
            if (skillProfile.getId() == null) {
                skillProfileMapper.insert(skillProfile);
            } else {
                skillProfileMapper.updateById(skillProfile);
            }
        } catch (Exception e) {
            // 画像写入失败不影响测评记录落库，结果页仍可按 answer_json 重算
            log.error("能力画像写入失败, userId: {}, recordId: {}", record.getUserId(), record.getId(), e);
        }

        // 知识点掌握度初始化（失败不阻断测评落库，掌握度页懒迁移兜底）
        try {
            masteryService.writeFromAssessment(record.getUserId(), answers);
        } catch (Exception e) {
            log.error("知识点掌握度写入失败, userId: {}, recordId: {}", record.getUserId(), record.getId(), e);
        }

        // 学习行为采集 + 掌握度驱动的路线调整（阶段4，失败不阻断测评落库）
        try {
            learningRecordService.record(record.getUserId(), "assess", null, null, null,
                    null, "完成 " + record.getLanguage() + " 能力测评，得分 " + record.getScore());
            pathAdjustService.adjustByMastery(record.getUserId());
        } catch (Exception e) {
            log.error("测评后路线调整失败, userId: {}, recordId: {}", record.getUserId(), record.getId(), e);
        }

        // 首次为当前学习目标生成路线，已有路线继续由掌握度更新。
        try {
            UserProfileVO profile = userProfileService.getProfileVO(record.getUserId());
            if (profile != null && StringUtils.isNotBlank(profile.getPreferredLanguage())
                    && AssessmentLanguage.fromPreferredLanguage(profile.getPreferredLanguage()) == language
                    && learningPathService.count(new QueryWrapper<LearningPath>()
                            .eq("user_id", record.getUserId()).eq("status", "active")) == 0) {
                learningPathService.generateTemplatePath(record.getUserId(),
                        profile.getPreferredLanguage(),
                        StringUtils.defaultIfBlank(profile.getTargetDirection(), "综合学习"));
            }
        } catch (Exception e) {
            log.error("测评后自动生成路线失败, userId: {}, recordId: {}", record.getUserId(), record.getId(), e);
        }
    }

    private List<AssessmentResultVO.RadarItemVO> buildRadar(List<ThemeResultVO> themeResults) {
        List<AssessmentResultVO.RadarItemVO> radar = new ArrayList<>();
        for (ThemeResultVO t : themeResults) {
            AssessmentResultVO.RadarItemVO item = new AssessmentResultVO.RadarItemVO();
            item.setName(t.getName());
            item.setValue(t.getMastery());
            radar.add(item);
        }
        return radar;
    }

    private List<AssessmentResultVO.SkillItemVO> buildSkills(List<ThemeResultVO> themeResults) {
        List<AssessmentResultVO.SkillItemVO> skills = new ArrayList<>();
        for (ThemeResultVO t : themeResults) {
            AssessmentResultVO.SkillItemVO item = new AssessmentResultVO.SkillItemVO();
            item.setTag(t.getTag());
            item.setName(t.getName());
            item.setLevel(t.getLevel());
            item.setMastery(t.getMastery());
            skills.add(item);
        }
        return skills;
    }

    private String buildSummary(List<ThemeResultVO> themeResults, Integer totalScore) {
        // 画像缺失时的模板兜底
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
        return "你的初始能力测评总分为 " + totalScore + " 分。掌握最好的模块是 " + best.getName() +
                "（" + best.getMastery() + " 分），相对薄弱的是 " + worst.getName() + "（" + worst.getMastery() +
                " 分）。建议优先巩固 " + worst.getName() + " 相关基础，再循序渐进地提升其他模块。";
    }

    // ==================== VO 装配 ====================

    private AssessmentQuestionVO buildQuestionVO(AssessmentQuestion question, List<AssessmentAnswerItem> answers, NextTarget target, int totalCount) {
        AssessmentQuestionVO vo = new AssessmentQuestionVO();
        vo.setQuestionId(question.getId());
        vo.setTheme(question.getTheme());
        vo.setThemeName(question.getThemeName());
        vo.setType(question.getType());
        vo.setStem(question.getStem());
        if ("choice".equals(question.getType())) {
            vo.setOptions(List.of(question.getOptionA(), question.getOptionB(), question.getOptionC(), question.getOptionD()));
        } else if ("judge".equals(question.getType())) {
            vo.setOptions(List.of("正确", "错误"));
        } else {
            vo.setOptions(null);
        }
        long themeAnsweredCount = answers.stream().filter(a -> question.getTheme().equals(a.getTheme())).count();
        vo.setQuestionIndex(answers.size() + 1);
        vo.setTotalCount(totalCount);
        vo.setAnsweredCount(answers.size());
        vo.setThemeAnsweredCount((int) themeAnsweredCount);
        vo.setThemeTotalCount(AssessmentLanguage.QUESTIONS_PER_THEME);
        if ("short_answer".equals(question.getType())) {
            vo.setMaxScore(100);
        }
        return vo;
    }

    private AssessmentSubmitVO buildReplayVO(AssessmentRecord record, List<AssessmentAnswerItem> answers, AssessmentAnswerItem stored) {
        AssessmentQuestion question = questionMapper.selectById(stored.getQid());
        AssessmentSubmitVO vo = new AssessmentSubmitVO();
        vo.setRecordId(record.getId());
        vo.setFinished(record.getStatus() == 1
                || answers.size() >= AssessmentLanguage.byTag(record.getLanguage()).totalQuestions());
        vo.setCorrect(stored.getCorrect());
        vo.setScore(stored.getScore());
        vo.setCorrectAnswer(question == null ? null : question.getCorrectAnswer());
        vo.setAnalysis(question == null ? null : question.getAnalysis());
        vo.setAiReason(stored.getAiReason());
        return vo;
    }

    // ==================== 工具方法 ====================

    private AssessmentRecord checkAndGetRecord(Long recordId, Long userId) {
        if (recordId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数不能为空");
        }
        AssessmentRecord record = this.getById(recordId);
        if (record == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "测评记录不存在");
        }
        if (!record.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "无权访问该测评记录");
        }
        return record;
    }

    private List<AssessmentAnswerItem> parseAnswers(String answerJson) {
        if (StringUtils.isBlank(answerJson)) {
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
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "测评数据异常");
        }
    }

    private String buildAnswerJson(String startLevel, List<AssessmentAnswerItem> answers) {
        JSONObject json = new JSONObject();
        json.set("startLevel", startLevel);
        json.set("answers", answers);
        return json.toString();
    }

    private String getAssessmentTitle(Long assessmentId) {
        Assessment assessment = assessmentMapper.selectById(assessmentId);
        return assessment == null ? null : assessment.getTitle();
    }

    private String mapLevelToDifficulty(String currentLevel) {
        if ("advanced".equals(currentLevel)) {
            return "hard";
        }
        if ("beginner".equals(currentLevel)) {
            return "easy";
        }
        return "medium";
    }

    private void updateRecordWithRetry(AssessmentRecord record) {
        boolean updated = this.updateById(record);
        if (!updated) {
            // 乐观锁冲突：重读最新版本后重试一次
            AssessmentRecord fresh = this.getById(record.getId());
            fresh.setAnswerJson(record.getAnswerJson());
            fresh.setScore(record.getScore());
            fresh.setStatus(record.getStatus());
            fresh.setDuration(record.getDuration());
            fresh.setResultJson(record.getResultJson());
            fresh.setSummary(record.getSummary());
            fresh.setLanguage(record.getLanguage());
            boolean retried = this.updateById(fresh);
            if (!retried) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "提交冲突，请重试");
            }
        }
    }

    // ==================== 内部数据类 ====================

    /**
     * 出题槽位目标（主题 + 题型 + 难度）
     */
    @Data
    private static class NextTarget {
        private final AssessmentLanguage.Theme theme;
        private final String type;
        private final String difficulty;

        NextTarget(AssessmentLanguage.Theme theme, String type, String difficulty) {
            this.theme = theme;
            this.type = type;
            this.difficulty = difficulty;
        }
    }

    /**
     * 判分结果
     */
    @Data
    private static class GradedResult {
        private final boolean correct;
        private final int score;
        private final String aiReason;

        GradedResult(boolean correct, int score, String aiReason) {
            this.correct = correct;
            this.score = score;
            this.aiReason = aiReason;
        }
    }
}
