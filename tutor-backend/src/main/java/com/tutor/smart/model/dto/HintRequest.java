package com.tutor.smart.model.dto;

import lombok.Data;
import java.io.Serializable;

/**
 * 渐进式提示请求（阶段6）
 *
 * <p>提示层级不由前端决定：服务端按该题已发放的提示条数推进，防止跳级直接索要答案。
 */
@Data
public class HintRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 题目 id */
    private Long problemId;

    /** 学生当前写的代码（可空，有则提示会针对现有实现） */
    private String code;

    /** 代码语言 */
    private String language;

    /** 当前报错或判题结果（可空） */
    private String errorMsg;
}
