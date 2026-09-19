package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 学习路径主表实体
 */
@Data
@TableName("learning_path")
public class LearningPath implements Serializable {
    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;        // 关联用户ID

    private String name;        // 路径名称

    private String language;    // 目标语言

    private String target;      // 攻克方向

    /** 状态 active 进行中 / archived 已归档（阶段4加列） */
    private String status;

    /** 进度 0-100（阶段4加列，已完成节点数/节点总数） */
    private Integer progress;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}