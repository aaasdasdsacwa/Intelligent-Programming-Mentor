package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 知识点实体（全系统掌握度计算最小单位）
 */
@Data
@TableName("knowledge_point")
public class KnowledgePoint implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long categoryId;

    /** 知识点 tag（题库 knowledge_tag 原文，阶段4/5映射键） */
    private String tag;

    private String name;

    private String description;

    /** easy / medium / hard */
    private String difficulty;

    /** 主题内学习顺序 */
    private Integer sort;

    /** 状态 0草稿 1启用 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
