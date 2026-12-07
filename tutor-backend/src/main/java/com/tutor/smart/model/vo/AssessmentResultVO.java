package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 测评结果视图（含能力画像数据）
 */
@Data
public class AssessmentResultVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long recordId;

    private String title;

    private String language;

    private String languageName;

    /** 总分 0-100 */
    private Integer totalScore;

    /** 用时（秒） */
    private Integer duration;

    private LocalDateTime finishedAt;

    private List<ThemeResultVO> themeResults;

    /** 雷达图维度：[{name, value}] */
    private List<RadarItemVO> radar;

    /** 技能标签：[{tag, name, level, mastery}] */
    private List<SkillItemVO> skills;

    /** AI 生成的能力评价摘要（降级为模板文案） */
    private String summary;

    private UserProfileVO profile;

    /**
     * 雷达图单维度
     */
    @Data
    public static class RadarItemVO implements Serializable {
        private static final long serialVersionUID = 1L;

        private String name;
        private Integer value;
    }

    /**
     * 技能标签项
     */
    @Data
    public static class SkillItemVO implements Serializable {
        private static final long serialVersionUID = 1L;

        private String tag;
        private String name;
        private String level;
        private Integer mastery;
    }
}
