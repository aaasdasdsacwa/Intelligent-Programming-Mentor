package com.tutor.smart.model.vo;

import com.tutor.smart.model.dto.LearningTarget;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户学习画像视图
 */
@Data
public class UserProfileVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private Long userId;

    private String targetDirection;

    private String currentLevel;

    private String preferredLanguage;

    private List<LearningTarget> learningTargets;

    private String learningGoal;

    private Integer weeklyStudyHours;

    private String bio;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
