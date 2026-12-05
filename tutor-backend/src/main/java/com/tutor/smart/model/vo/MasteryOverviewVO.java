package com.tutor.smart.model.vo;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户知识点掌握度总览 VO（按 语言 → 主题 分组，只返回有掌握度数据的节点）
 */
@Data
public class MasteryOverviewVO {

    /** 是否有任何掌握度数据（无测评记录时为 false，前端展示空态引导） */
    private Boolean hasAssessment;

    /** 最近一次测评的语言 tag（如 java），用于前端默认激活 tab */
    private String latestAssessmentLanguage;

    private List<LanguageMasteryVO> languages = new ArrayList<>();

    @Data
    public static class LanguageMasteryVO {
        private String tag;
        private String name;
        private List<ThemeMasteryVO> themes = new ArrayList<>();
    }

    @Data
    public static class ThemeMasteryVO {
        private Long categoryId;
        private String categoryName;
        /** 主题内已测知识点的掌握度均值 */
        private Integer avgMastery;
        /** 主题内掌握度 >=70 的点数 */
        private Integer masteredCount;
        private Integer pointCount;
        private List<PointMasteryVO> points = new ArrayList<>();
    }

    @Data
    public static class PointMasteryVO {
        private Long pointId;
        private String tag;
        private String name;
        private Integer masteryLevel;
        /** L1 入门 / L2 进阶 / L3 熟练 */
        private String level;
        private Integer correctCount;
        private Integer wrongCount;
        private LocalDateTime lastPracticeTime;
    }
}
