package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 分析记录实体（阶段6：代码诊断报告归档）
 */
@Data
@TableName("ai_analysis_record")
public class AiAnalysisRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** submission 提交记录 / problem 题目 */
    private String targetType;

    /** 按 targetType 指向 question_submit.id 或 problem.id */
    private Long targetId;

    /** 冗余题目 id（分析历史列表直接显示题名） */
    private Long problemId;

    /** 分析报告全文（Markdown） */
    private String analysisContent;

    private String model;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
