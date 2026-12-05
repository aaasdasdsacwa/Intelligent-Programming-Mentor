package com.tutor.smart.model.dto;

import lombok.Data;
import java.util.List;

/**
 * 强化训练生成请求
 */
@Data
public class StrengthenGenerateRequest {

    /** 题目数量（默认 10，1-30） */
    private Integer count;

    /** 指定知识点（缺省时自动取薄弱点 + 未掌握客观错题的知识点） */
    private List<Long> pointIds;
}
