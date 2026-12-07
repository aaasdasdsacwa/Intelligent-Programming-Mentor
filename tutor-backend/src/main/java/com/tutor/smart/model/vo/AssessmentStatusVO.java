package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;
import java.util.List;

/**
 * 测评状态聚合视图（首页引导横幅判定依据）
 */
@Data
public class AssessmentStatusVO implements Serializable {
    private static final long serialVersionUID = 1L;

    /** 是否已填写学习画像 */
    private Boolean hasProfile;

    /** 是否已完成过测评 */
    private Boolean hasFinishedAssessment;

    /** 是否已有能力画像 */
    private Boolean hasSkillProfile;

    /** 进行中测评记录 ID（无则 null） */
    private Long inProgressRecordId;

    private String defaultLanguage;

    private List<LanguageStatus> languages;

    public record LanguageStatus(
            String tag,
            String name,
            int totalQuestions,
            Long inProgressRecordId,
            int answeredCount,
            Long latestResultRecordId
    ) {}
}
