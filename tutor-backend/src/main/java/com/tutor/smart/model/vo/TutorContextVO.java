package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 导师学情上下文（阶段6：导师页侧栏展示，同时是注入 Prompt 的同一份数据）
 */
@Data
public class TutorContextVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String nickname;

    /** 目标方向，如 Java后端 */
    private String targetDirection;

    /** beginner / intermediate / advanced */
    private String currentLevel;

    private String preferredLanguage;

    /** 是否已完成能力测评（未完成时导师只能泛泛而谈，前端据此给引导） */
    private Boolean hasAssessment;

    /** 已覆盖的知识点数 */
    private Integer pointCount;

    /** 平均掌握度 */
    private Integer averageMastery;

    /** 未掌握错题数 */
    private Integer wrongUnmasteredCount;

    /** 薄弱知识点（掌握度 < 40，最多 8 个） */
    private List<WeakPoint> weakPoints = new ArrayList<>();

    @Data
    public static class WeakPoint implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long pointId;
        private String name;
        private Integer masteryLevel;
    }
}
