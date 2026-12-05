package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;

/**
 * AI 代码分析请求（阶段6）
 *
 * <p>两种入口二选一：
 * <ul>
 *   <li>传 submissionId —— 分析一条历史提交，代码/语言/判题结果由服务端回查，学生改不了</li>
 *   <li>传 problemId + code —— 做题台现场诊断当前编辑器里的代码</li>
 * </ul>
 */
@Data
public class AnalysisRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 提交记录 id（优先） */
    private Long submissionId;

    /** 题目 id（现场诊断时必填） */
    private Long problemId;

    /** 代码（现场诊断时必填） */
    private String code;

    /** 代码语言 */
    private String language;

    /** 编译或运行报错信息（可空） */
    private String errorMsg;
}
