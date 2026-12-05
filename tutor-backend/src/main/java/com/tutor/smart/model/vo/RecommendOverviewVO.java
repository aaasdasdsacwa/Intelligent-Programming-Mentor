package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 个性化推荐总览 VO（薄弱知识点 + 资源/课程章节/编程题 + 推荐课程）
 */
@Data
public class RecommendOverviewVO {

    private Boolean hasAssessment;

    private String latestAssessmentLanguage;

    /** 已掌握（>=70）知识点数 */
    private Integer strongCount;

    /** 薄弱知识点 Top5（mastery<40 升序） */
    private List<WeakPointVO> weakPoints = new ArrayList<>();

    /** 推荐课程（按命中薄弱点数倒序） */
    private List<CourseVO> courses = new ArrayList<>();

    @Data
    public static class WeakPointVO {
        private Long pointId;
        private String tag;
        private String name;
        private Integer masteryLevel;
        /** L1 入门 / L2 进阶 / L3 熟练 */
        private String level;
        private List<PointResourceVO> resources = new ArrayList<>();
        private List<PointChapterVO> courseChapters = new ArrayList<>();
        private List<ProblemVO> problems = new ArrayList<>();
        /** 题库客观题（按 knowledge_point_id 精确关联，自学模式含答案） */
        private List<BankQuestionVO> bankQuestions = new ArrayList<>();
    }

    @Data
    public static class PointResourceVO {
        private Long id;
        private String type;
        private String title;
        private String url;
    }

    @Data
    public static class PointChapterVO {
        private Long courseId;
        private String courseTitle;
        private Long chapterId;
        private String chapterTitle;
        private Integer sequence;
    }

    @Data
    public static class ProblemVO {
        private Long id;
        private String title;
        private String difficulty;
        /** 命中的题库标签元素（如 string） */
        private String matchTag;
        private String reason;
    }

    @Data
    public static class CourseVO {
        private Long courseId;
        private String title;
        private Integer chapterCount;
        /** 覆盖的薄弱知识点数 */
        private Integer matchedWeakCount;
        private String reason;
    }

    @Data
    public static class BankQuestionVO {
        private Long questionId;
        /** choice/judge/short_answer */
        private String type;
        private String difficulty;
        /** 题干（截断，详情见选项与答案字段） */
        private String stem;
        private List<String> options;
        private String correctAnswer;
        private String analysis;
        private String themeName;
    }
}
