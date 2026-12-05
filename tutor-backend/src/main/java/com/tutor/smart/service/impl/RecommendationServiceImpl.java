package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.tutor.smart.mapper.AssessmentQuestionMapper;
import com.tutor.smart.mapper.AssessmentRecordMapper;
import com.tutor.smart.mapper.CourseChapterMapper;
import com.tutor.smart.mapper.CourseMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.LearningResourceMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.ProblemMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.model.entity.AssessmentQuestion;
import com.tutor.smart.model.entity.AssessmentRecord;
import com.tutor.smart.model.entity.Course;
import com.tutor.smart.model.entity.CourseChapter;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.LearningResource;
import com.tutor.smart.model.entity.Problem;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.vo.RecommendOverviewVO;
import com.tutor.smart.service.RecommendationService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 个性化推荐服务实现类
 * 四合一推荐：薄弱知识点（mastery<40 Top5）+ 学习资源/课程章节 + 按知识点关联的编程题
 * + 按知识点精确关联的题库客观题 + 推荐课程
 */
@Service
@Slf4j
public class RecommendationServiceImpl implements RecommendationService {

    private static final int WEAK_THRESHOLD = 40;
    private static final int WEAK_LIMIT = 5;
    private static final int STRONG_THRESHOLD = 70;
    private static final int ITEM_LIMIT = 3;

    private static final Map<String, Integer> DIFFICULTY_ORDER = Map.of("easy", 0, "medium", 1, "hard", 2);

    @Autowired
    private AssessmentRecordMapper recordMapper;

    @Autowired
    private AssessmentQuestionMapper questionMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private KnowledgePointMapper pointMapper;

    @Autowired
    private LearningResourceMapper resourceMapper;

    @Autowired
    private CourseChapterMapper chapterMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private ProblemMapper problemMapper;

    @Autowired
    private ProblemKnowledgeMapper problemKnowledgeMapper;

    @Override
    public RecommendOverviewVO getOverview(Long userId) {
        RecommendOverviewVO vo = new RecommendOverviewVO();
        QueryWrapper<AssessmentRecord> recordWrapper = new QueryWrapper<>();
        recordWrapper.eq("user_id", userId).eq("status", 1).orderByDesc("id").last("LIMIT 1");
        AssessmentRecord latest = recordMapper.selectOne(recordWrapper);
        vo.setHasAssessment(latest != null);
        vo.setLatestAssessmentLanguage(latest == null ? null : latest.getLanguage());
        if (latest == null) {
            return vo;
        }

        Long strongCount = masteryMapper.selectCount(new QueryWrapper<UserKnowledgeMastery>()
                .eq("user_id", userId).ge("mastery_level", STRONG_THRESHOLD));
        vo.setStrongCount(strongCount == null ? 0 : strongCount.intValue());

        // 薄弱知识点 Top5（mastery<40 升序）
        List<UserKnowledgeMastery> weakRows = masteryMapper.selectList(new QueryWrapper<UserKnowledgeMastery>()
                .eq("user_id", userId).lt("mastery_level", WEAK_THRESHOLD)
                .orderByAsc("mastery_level").last("LIMIT " + WEAK_LIMIT));
        if (weakRows.isEmpty()) {
            return vo;
        }
        Map<Long, KnowledgePoint> pointMap = pointMapper.selectBatchIds(
                        weakRows.stream().map(UserKnowledgeMastery::getKnowledgePointId).toList())
                .stream().collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));

        // 全量编程题（标签回退匹配用）
        List<Problem> allProblems = problemMapper.selectList(null);
        // 全量章节+课程（课程推荐与章节关联共用）
        Map<Long, Course> courseMap = courseMapper.selectList(null).stream()
                .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
        // courseId → 命中的薄弱知识点集合（课程推荐排序依据）
        Map<Long, Set<Long>> courseWeakHits = new LinkedHashMap<>();
        Map<Long, String> courseWeakNames = new HashMap<>();

        for (UserKnowledgeMastery row : weakRows) {
            KnowledgePoint point = pointMap.get(row.getKnowledgePointId());
            if (point == null) {
                continue;
            }
            RecommendOverviewVO.WeakPointVO wp = new RecommendOverviewVO.WeakPointVO();
            wp.setPointId(point.getId());
            wp.setTag(point.getTag());
            wp.setName(point.getName());
            wp.setMasteryLevel(row.getMasteryLevel());
            wp.setLevel(levelOf(row.getMasteryLevel()));

            // 学习资源 limit 3
            List<LearningResource> resources = resourceMapper.selectList(new QueryWrapper<LearningResource>()
                    .eq("knowledge_point_id", point.getId()).last("LIMIT " + ITEM_LIMIT));
            for (LearningResource res : resources) {
                RecommendOverviewVO.PointResourceVO rv = new RecommendOverviewVO.PointResourceVO();
                rv.setId(res.getId());
                rv.setType(res.getType());
                rv.setTitle(res.getTitle());
                rv.setUrl(res.getUrl());
                wp.getResources().add(rv);
            }

            // 课程章节（经 chapter.resource_id → resource.knowledge_point_id 链条）limit 3
            if (!resources.isEmpty()) {
                List<Long> resourceIds = resources.stream().map(LearningResource::getId).toList();
                List<CourseChapter> chapters = chapterMapper.selectList(new QueryWrapper<CourseChapter>()
                        .in("resource_id", resourceIds).orderByAsc("sequence").last("LIMIT " + ITEM_LIMIT));
                for (CourseChapter ch : chapters) {
                    Course course = courseMap.get(ch.getCourseId());
                    RecommendOverviewVO.PointChapterVO cv = new RecommendOverviewVO.PointChapterVO();
                    cv.setCourseId(ch.getCourseId());
                    cv.setCourseTitle(course == null ? null : course.getTitle());
                    cv.setChapterId(ch.getId());
                    cv.setChapterTitle(ch.getTitle());
                    cv.setSequence(ch.getSequence());
                    wp.getCourseChapters().add(cv);
                    // 课程命中统计（一个薄弱点在一个课程中只计一次）
                    courseWeakHits.computeIfAbsent(ch.getCourseId(), k -> new HashSet<>()).add(point.getId());
                }
            }

            // 匹配编程题：优先 problem_knowledge 精确挂载，没有映射时再按 tag 后缀回退
            List<Long> linkedIds = problemKnowledgeMapper.selectList(
                            new QueryWrapper<ProblemKnowledge>().eq("knowledge_point_id", point.getId()))
                    .stream().map(ProblemKnowledge::getProblemId).filter(id -> id != null).distinct().toList();
            if (!linkedIds.isEmpty()) {
                Map<Long, Problem> linkedMap = problemMapper.selectBatchIds(linkedIds).stream()
                        .collect(Collectors.toMap(Problem::getId, Function.identity(), (a, b) -> a));
                for (Long problemId : linkedIds) {
                    Problem problem = linkedMap.get(problemId);
                    if (problem == null) {
                        continue;
                    }
                    RecommendOverviewVO.ProblemVO pv = new RecommendOverviewVO.ProblemVO();
                    pv.setId(problem.getId());
                    pv.setTitle(problem.getTitle());
                    pv.setDifficulty(problem.getDifficulty());
                    pv.setMatchTag(point.getTag());
                    pv.setReason("本题挂在薄弱点「" + point.getName() + "」下，建议优先练习");
                    wp.getProblems().add(pv);
                    if (wp.getProblems().size() >= ITEM_LIMIT) {
                        break;
                    }
                }
            } else {
                String pointSuffix = suffixOf(point.getTag());
                for (Problem problem : allProblems) {
                    if (problem.getTags() == null || pointSuffix == null) {
                        continue;
                    }
                    for (String element : problem.getTags().split(",")) {
                        if (pointSuffix.equals(element.trim().toLowerCase(Locale.ROOT))) {
                            RecommendOverviewVO.ProblemVO pv = new RecommendOverviewVO.ProblemVO();
                            pv.setId(problem.getId());
                            pv.setTitle(problem.getTitle());
                            pv.setDifficulty(problem.getDifficulty());
                            pv.setMatchTag(element.trim());
                            pv.setReason("薄弱点「" + point.getName() + "」需要巩固，该题标签「" + element.trim()
                                    + "」与之匹配，建议优先练习");
                            wp.getProblems().add(pv);
                            break;
                        }
                    }
                    if (wp.getProblems().size() >= ITEM_LIMIT) {
                        break;
                    }
                }
            }

            // 题库客观题：按 knowledge_point_id 精确关联（阶段5 全部回填），easy→hard 取 3 道
            List<AssessmentQuestion> bankQuestions = questionMapper.selectList(new QueryWrapper<AssessmentQuestion>()
                    .eq("knowledge_point_id", point.getId()));
            bankQuestions.sort(Comparator
                    .comparingInt((AssessmentQuestion q) -> DIFFICULTY_ORDER.getOrDefault(q.getDifficulty(), 1))
                    .thenComparingLong(AssessmentQuestion::getId));
            for (AssessmentQuestion q : bankQuestions.subList(0, Math.min(ITEM_LIMIT, bankQuestions.size()))) {
                RecommendOverviewVO.BankQuestionVO bq = new RecommendOverviewVO.BankQuestionVO();
                bq.setQuestionId(q.getId());
                bq.setType(q.getType());
                bq.setDifficulty(q.getDifficulty());
                bq.setStem(StringUtils.abbreviate(q.getStem(), 60));
                if ("choice".equals(q.getType())) {
                    bq.setOptions(List.of(q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD()));
                } else if ("judge".equals(q.getType())) {
                    bq.setOptions(List.of("正确", "错误"));
                }
                bq.setCorrectAnswer(q.getCorrectAnswer());
                bq.setAnalysis(q.getAnalysis());
                bq.setThemeName(q.getThemeName());
                wp.getBankQuestions().add(bq);
            }
            vo.getWeakPoints().add(wp);
        }

        // 课程命中的薄弱点名（推荐理由文案）
        for (Map.Entry<Long, Set<Long>> entry : courseWeakHits.entrySet()) {
            courseWeakNames.put(entry.getKey(), entry.getValue().stream()
                    .map(id -> pointMap.get(id) == null ? null : pointMap.get(id).getName())
                    .filter(n -> n != null && !n.isEmpty())
                    .collect(Collectors.joining("、")));
        }

        // 推荐课程：按命中薄弱点数倒序
        List<Long> sortedCourseIds = courseWeakHits.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue().size(), a.getValue().size()))
                .map(Map.Entry::getKey)
                .toList();
        for (Long courseId : sortedCourseIds) {
            Course course = courseMap.get(courseId);
            if (course == null) {
                continue;
            }
            Set<Long> hits = courseWeakHits.get(courseId);
            RecommendOverviewVO.CourseVO cv = new RecommendOverviewVO.CourseVO();
            cv.setCourseId(courseId);
            cv.setTitle(course.getTitle());
            cv.setChapterCount(Math.toIntExact(chapterMapper.selectCount(
                    new QueryWrapper<CourseChapter>().eq("course_id", courseId))));
            cv.setMatchedWeakCount(hits.size());
            cv.setReason("覆盖 " + hits.size() + " 个薄弱知识点（" + courseWeakNames.getOrDefault(courseId, "") + "）");
            vo.getCourses().add(cv);
        }
        return vo;
    }

    /**
     * 知识点 tag 的冒号后缀（如 java-basics:string → string），无冒号返回原文
     */
    private String suffixOf(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        int idx = tag.lastIndexOf(":");
        return (idx >= 0 ? tag.substring(idx + 1) : tag).toLowerCase(Locale.ROOT);
    }

    private static String levelOf(Integer mastery) {
        if (mastery == null) {
            return "L1";
        }
        return mastery >= 70 ? "L3" : (mastery >= 40 ? "L2" : "L1");
    }
}
