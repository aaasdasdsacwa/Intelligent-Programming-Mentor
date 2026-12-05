package com.tutor.smart.model.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 知识点详情 VO（含依赖关系、学习资源、关联课程章节与当前用户掌握度）
 */
@Data
public class PointDetailVO {

    private Long id;

    private String tag;

    private String name;

    private String description;

    private String difficulty;

    private Long categoryId;

    private String categoryName;

    private String languageName;

    /** 前置知识点（本点作 child 的 prerequisite 边的 parent 侧） */
    private List<RelationPointVO> prerequisites = new ArrayList<>();

    /** 后继知识点（本点作 parent 的 prerequisite 边的 child 侧） */
    private List<RelationPointVO> nextPoints = new ArrayList<>();

    /** 相关知识点（双向） */
    private List<RelationPointVO> related = new ArrayList<>();

    private List<PointResourceVO> resources = new ArrayList<>();

    /** 关联课程章节（经 course_chapter.resource_id → learning_resource.knowledge_point_id 链条推导） */
    private List<PointChapterVO> courseChapters = new ArrayList<>();

    /** 当前用户在该点的掌握度（未测评则为 null） */
    private MasteryBriefVO mastery;

    /** 关联知识点（依赖关系图中的相邻点） */
    @Data
    public static class RelationPointVO {
        private Long pointId;
        private String tag;
        private String name;
        private String difficulty;
        private String relationType;
    }

    @Data
    public static class PointResourceVO {
        private Long id;
        private String type;
        private String title;
        private String url;
        private String description;
    }

    @Data
    public static class PointChapterVO {
        private Long courseId;
        private String courseTitle;
        private Long chapterId;
        private String chapterTitle;
        private Integer sequence;
    }

    /** 用户知识点掌握度简要 */
    @Data
    public static class MasteryBriefVO {
        private Integer masteryLevel;
        /** L1 入门 / L2 进阶 / L3 熟练 */
        private String level;
        private Integer correctCount;
        private Integer wrongCount;
        private LocalDateTime lastPracticeTime;
    }
}
