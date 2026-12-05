package com.tutor.smart.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.tutor.smart.common.BusinessException;
import com.tutor.smart.common.ErrorCode;
import com.tutor.smart.mapper.CourseChapterMapper;
import com.tutor.smart.mapper.CourseMapper;
import com.tutor.smart.mapper.KnowledgeCategoryMapper;
import com.tutor.smart.mapper.KnowledgePointMapper;
import com.tutor.smart.mapper.KnowledgeRelationMapper;
import com.tutor.smart.mapper.LearningResourceMapper;
import com.tutor.smart.mapper.ProblemKnowledgeMapper;
import com.tutor.smart.mapper.ProblemMapper;
import com.tutor.smart.mapper.UserKnowledgeMasteryMapper;
import com.tutor.smart.model.entity.Course;
import com.tutor.smart.model.entity.CourseChapter;
import com.tutor.smart.model.entity.KnowledgeCategory;
import com.tutor.smart.model.entity.KnowledgePoint;
import com.tutor.smart.model.entity.KnowledgeRelation;
import com.tutor.smart.model.entity.LearningResource;
import com.tutor.smart.model.entity.ProblemKnowledge;
import com.tutor.smart.model.entity.UserKnowledgeMastery;
import com.tutor.smart.model.vo.CategoryNodeVO;
import com.tutor.smart.model.vo.PointDetailVO;
import com.tutor.smart.model.vo.ProblemVO;
import com.tutor.smart.service.KnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 知识点体系服务实现类
 */
@Service
@Slf4j
public class KnowledgeServiceImpl extends ServiceImpl<KnowledgePointMapper, KnowledgePoint> implements KnowledgeService {

    @Autowired
    private KnowledgeCategoryMapper categoryMapper;

    @Autowired
    private KnowledgeRelationMapper relationMapper;

    @Autowired
    private LearningResourceMapper resourceMapper;

    @Autowired
    private CourseChapterMapper chapterMapper;

    @Autowired
    private CourseMapper courseMapper;

    @Autowired
    private UserKnowledgeMasteryMapper masteryMapper;

    @Autowired
    private ProblemKnowledgeMapper problemKnowledgeMapper;

    @Autowired
    private ProblemMapper problemMapper;

    /** 前端表单语言值 → 知识分类语言名（CPlusPlus 与分类名 C++ 不一致） */
    private static final Map<String, String> LANGUAGE_CATEGORY_MAP = Map.of(
            "Java", "Java", "Python", "Python", "Go", "Go", "CPlusPlus", "C++", "JavaScript", "JavaScript");

    @Override
    public List<KnowledgePoint> listPointsByLanguage(String language) {
        if (StringUtils.isBlank(language)) {
            return List.of();
        }
        String categoryName = LANGUAGE_CATEGORY_MAP.getOrDefault(language, language);
        KnowledgeCategory langCat = categoryMapper.selectOne(new QueryWrapper<KnowledgeCategory>()
                .eq("parent_id", 1L).eq("name", categoryName).last("LIMIT 1"));
        if (langCat == null) {
            return List.of();
        }
        List<Long> themeIds = categoryMapper.selectList(new QueryWrapper<KnowledgeCategory>()
                        .eq("parent_id", langCat.getId()))
                .stream().map(KnowledgeCategory::getId).toList();
        if (themeIds.isEmpty()) {
            return List.of();
        }
        return this.baseMapper.selectList(new QueryWrapper<KnowledgePoint>()
                .in("category_id", themeIds).eq("status", 1).orderByAsc("sort").orderByAsc("id"));
    }

    @Override
    public List<ProblemVO> listProblemsByPoint(Long pointId) {
        if (pointId == null || pointId <= 0) {
            return List.of();
        }
        List<Long> problemIds = problemKnowledgeMapper.selectList(
                        new QueryWrapper<ProblemKnowledge>().eq("knowledge_point_id", pointId))
                .stream().map(ProblemKnowledge::getProblemId).distinct().toList();
        if (problemIds.isEmpty()) {
            return List.of();
        }
        return problemMapper.selectBatchIds(problemIds).stream()
                .map(problem -> {
                    ProblemVO vo = new ProblemVO();
                    BeanUtils.copyProperties(problem, vo);
                    return vo;
                }).toList();
    }

    @Override
    public List<CategoryNodeVO> getTree() {
        // 全量加载（数据量小：30 分类 + 108 知识点，两次查询内存装配）
        List<KnowledgeCategory> categories = categoryMapper.selectList(
                new QueryWrapper<KnowledgeCategory>().orderByAsc("sort").orderByAsc("id"));
        List<KnowledgePoint> points = this.baseMapper.selectList(
                new QueryWrapper<KnowledgePoint>().eq("status", 1).orderByAsc("sort").orderByAsc("id"));

        // 知识点按主题分类分组
        Map<Long, List<KnowledgePoint>> pointsByCategory = points.stream()
                .collect(Collectors.groupingBy(KnowledgePoint::getCategoryId));

        // 语言节点（parentId=1，虚拟根不返回）
        List<KnowledgeCategory> languageCats = categories.stream()
                .filter(c -> c.getParentId() != null && c.getParentId() == 1L)
                .sorted(Comparator.comparing(KnowledgeCategory::getSort))
                .toList();

        List<CategoryNodeVO> result = new ArrayList<>();
        for (KnowledgeCategory langCat : languageCats) {
            CategoryNodeVO langNode = toNode(langCat);
            for (KnowledgeCategory themeCat : categories) {
                if (!langCat.getId().equals(themeCat.getParentId())) {
                    continue;
                }
                CategoryNodeVO themeNode = toNode(themeCat);
                List<KnowledgePoint> themePoints = pointsByCategory.getOrDefault(themeCat.getId(), List.of());
                for (KnowledgePoint p : themePoints) {
                    CategoryNodeVO.PointBriefVO pv = new CategoryNodeVO.PointBriefVO();
                    pv.setId(p.getId());
                    pv.setTag(p.getTag());
                    pv.setName(p.getName());
                    pv.setDifficulty(p.getDifficulty());
                    pv.setSort(p.getSort());
                    themeNode.getPoints().add(pv);
                }
                langNode.getChildren().add(themeNode);
            }
            result.add(langNode);
        }
        return result;
    }

    @Override
    public PointDetailVO getPointDetail(Long pointId, Long userId) {
        KnowledgePoint point = this.getById(pointId);
        if (point == null || point.getStatus() == null || point.getStatus() != 1) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "知识点不存在");
        }

        PointDetailVO vo = new PointDetailVO();
        vo.setId(point.getId());
        vo.setTag(point.getTag());
        vo.setName(point.getName());
        vo.setDescription(point.getDescription());
        vo.setDifficulty(point.getDifficulty());
        vo.setCategoryId(point.getCategoryId());

        KnowledgeCategory category = categoryMapper.selectById(point.getCategoryId());
        if (category != null) {
            vo.setCategoryName(category.getName());
            KnowledgeCategory languageCat = category.getParentId() == null ? null
                    : categoryMapper.selectById(category.getParentId());
            if (languageCat != null) {
                vo.setLanguageName(languageCat.getName());
            }
        }

        // 依赖关系：本点作 parent（后继/被相关）或作 child（前置/被相关）
        List<KnowledgeRelation> relations = relationMapper.selectList(new QueryWrapper<KnowledgeRelation>()
                .eq("parent_point_id", pointId).or().eq("child_point_id", pointId));
        List<Long> otherIds = relations.stream()
                .map(r -> r.getParentPointId().equals(pointId) ? r.getChildPointId() : r.getParentPointId())
                .distinct()
                .toList();
        Map<Long, KnowledgePoint> otherPointMap = otherIds.isEmpty() ? Map.of()
                : this.baseMapper.selectBatchIds(otherIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a));

        // 按点的学习顺序排序输出
        Comparator<KnowledgeRelation> bySort = Comparator.comparing(
                r -> otherPointMap.getOrDefault(r.getParentPointId().equals(pointId) ? r.getChildPointId() : r.getParentPointId(), new KnowledgePoint()).getSort(),
                Comparator.nullsLast(Integer::compareTo));
        relations.stream().sorted(bySort).forEach(r -> {
            boolean asChild = r.getChildPointId().equals(pointId);
            KnowledgePoint other = otherPointMap.get(asChild ? r.getParentPointId() : r.getChildPointId());
            if (other == null) {
                return;
            }
            PointDetailVO.RelationPointVO rv = toRelationVO(other, r.getRelationType());
            if ("related".equals(r.getRelationType())) {
                vo.getRelated().add(rv);
            } else if (asChild) {
                vo.getPrerequisites().add(rv);
            } else {
                vo.getNextPoints().add(rv);
            }
        });

        // 学习资源
        List<LearningResource> resources = resourceMapper.selectList(
                new QueryWrapper<LearningResource>().eq("knowledge_point_id", pointId));
        for (LearningResource res : resources) {
            PointDetailVO.PointResourceVO rv = new PointDetailVO.PointResourceVO();
            rv.setId(res.getId());
            rv.setType(res.getType());
            rv.setTitle(res.getTitle());
            rv.setUrl(res.getUrl());
            rv.setDescription(res.getDescription());
            vo.getResources().add(rv);
        }

        // 关联课程章节：course_chapter.resource_id → learning_resource.knowledge_point_id
        if (!resources.isEmpty()) {
            List<Long> resourceIds = resources.stream().map(LearningResource::getId).toList();
            List<CourseChapter> chapters = chapterMapper.selectList(
                    new QueryWrapper<CourseChapter>().in("resource_id", resourceIds).orderByAsc("sequence"));
            if (!chapters.isEmpty()) {
                Set<Long> courseIds = chapters.stream().map(CourseChapter::getCourseId).collect(Collectors.toSet());
                Map<Long, Course> courseMap = courseMapper.selectBatchIds(courseIds).stream()
                        .collect(Collectors.toMap(Course::getId, Function.identity(), (a, b) -> a));
                for (CourseChapter ch : chapters) {
                    Course course = courseMap.get(ch.getCourseId());
                    PointDetailVO.PointChapterVO cv = new PointDetailVO.PointChapterVO();
                    cv.setCourseId(ch.getCourseId());
                    cv.setCourseTitle(course == null ? null : course.getTitle());
                    cv.setChapterId(ch.getId());
                    cv.setChapterTitle(ch.getTitle());
                    cv.setSequence(ch.getSequence());
                    vo.getCourseChapters().add(cv);
                }
            }
        }

        // 当前用户掌握度（未测评则为 null）
        if (userId != null) {
            UserKnowledgeMastery mastery = masteryMapper.selectOne(new QueryWrapper<UserKnowledgeMastery>()
                    .eq("user_id", userId).eq("knowledge_point_id", pointId).last("LIMIT 1"));
            if (mastery != null) {
                PointDetailVO.MasteryBriefVO mv = new PointDetailVO.MasteryBriefVO();
                mv.setMasteryLevel(mastery.getMasteryLevel());
                mv.setLevel(levelOf(mastery.getMasteryLevel()));
                mv.setCorrectCount(mastery.getCorrectCount());
                mv.setWrongCount(mastery.getWrongCount());
                mv.setLastPracticeTime(mastery.getLastPracticeTime());
                vo.setMastery(mv);
            }
        }
        return vo;
    }

    private CategoryNodeVO toNode(KnowledgeCategory category) {
        CategoryNodeVO node = new CategoryNodeVO();
        node.setId(category.getId());
        node.setName(category.getName());
        node.setParentId(category.getParentId());
        node.setIcon(category.getIcon());
        node.setDescription(category.getDescription());
        node.setSort(category.getSort());
        return node;
    }

    private PointDetailVO.RelationPointVO toRelationVO(KnowledgePoint point, String relationType) {
        PointDetailVO.RelationPointVO rv = new PointDetailVO.RelationPointVO();
        rv.setPointId(point.getId());
        rv.setTag(point.getTag());
        rv.setName(point.getName());
        rv.setDifficulty(point.getDifficulty());
        rv.setRelationType(relationType);
        return rv;
    }

    private static String levelOf(Integer mastery) {
        if (mastery == null) {
            return "L1";
        }
        return mastery >= 70 ? "L3" : (mastery >= 40 ? "L2" : "L1");
    }
}
