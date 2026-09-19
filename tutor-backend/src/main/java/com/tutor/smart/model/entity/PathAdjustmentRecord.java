package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 路线调整记录实体（动态路径的核心凭证）
 */
@Data
@TableName("path_adjustment_record")
public class PathAdjustmentRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long pathId;

    /** mastery_change 掌握度变化 / user_feedback 用户反馈 / manual 手动 / ai_suggest AI建议 */
    private String reasonType;

    /** ai / system / admin / user */
    private String triggerBy;

    private String reason;

    /** 调整前节点快照 JSON 字符串 */
    private String beforeSnapshot;

    /** 调整后节点快照 JSON 字符串 */
    private String afterSnapshot;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
