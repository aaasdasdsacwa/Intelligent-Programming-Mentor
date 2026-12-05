package com.tutor.smart.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 分析记录视图（阶段6：代码分析历史）
 */
@Data
public class AnalysisRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** submission 提交记录 / problem 题目 */
    private String targetType;

    private Long targetId;

    private Long problemId;

    private String problemTitle;

    /** 报告全文（列表接口不返回，详情接口返回） */
    private String analysisContent;

    private String model;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
