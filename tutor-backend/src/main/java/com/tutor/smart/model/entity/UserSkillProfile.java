package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户能力画像实体（与 user 1:1）
 */
@Data
@TableName("user_skill_profile")
public class UserSkillProfile implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 技能标签与等级数组 JSON */
    private String skillsJson;

    /** 雷达图维度分值 JSON */
    private String radarJson;

    /** AI 生成的能力评价摘要 */
    private String summary;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
