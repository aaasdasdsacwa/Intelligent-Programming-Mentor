package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;
import java.util.List;

/**
 * 用户学习画像保存请求体
 */
@Data
public class UserProfileSaveRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String targetDirection;

    /** beginner / intermediate / advanced */
    private String currentLevel;

    private String preferredLanguage;

    private List<LearningTarget> learningTargets;

    private String learningGoal;

    private Integer weeklyStudyHours;

    private String bio;
}
