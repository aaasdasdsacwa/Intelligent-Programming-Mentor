package com.tutor.smart.model.vo;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * 路线调整记录 VO
 */
@Data
public class AdjustmentRecordVO {

    private Long id;

    private Long pathId;

    /** mastery_change 掌握度变化 / user_feedback 用户反馈 / manual 手动 / ai_suggest AI建议 */
    private String reasonType;

    /** ai / system / admin / user */
    private String triggerBy;

    private String reason;

    private String beforeSnapshot;

    private String afterSnapshot;

    private LocalDateTime createTime;
}
