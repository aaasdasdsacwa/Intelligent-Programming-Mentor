package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 渐进式提示返回体（阶段6）
 */
@Data
public class HintVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 本次提示层级 1 方向 / 2 思路 / 3 关键实现 */
    private Integer level;

    /** 最大层级（到顶后不再发放，引导去看代码分析） */
    private Integer maxLevel;

    /** 层级名称，前端直接展示 */
    private String levelName;

    /** 提示正文（Markdown） */
    private String content;

    /** 是否还有下一级 */
    private Boolean hasMore;

    /** 三级提示是否已用尽（用尽后不再调用大模型，收尾文案由前端给） */
    private Boolean exhausted;

    /** 承载提示的会话 id */
    private Long sessionId;

    /** 该题命中的知识点名（用于"这题在考什么"） */
    private List<String> pointNames = new ArrayList<>();

    /** 历史已发放的提示（刷新页面后回放） */
    private List<ChatMessageVO> history = new ArrayList<>();
}
