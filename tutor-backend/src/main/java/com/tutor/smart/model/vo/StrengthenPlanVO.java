package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/**
 * 强化训练计划 VO（薄弱点 + 错题统计，前端训练生成前的概览）
 */
@Data
public class StrengthenPlanVO {

    /** 薄弱知识点（mastery < 40，按掌握度升序，最多 10 个） */
    private List<WeakPointVO> weakPoints = new ArrayList<>();

    /** 错题本总条数 */
    private Integer wrongCount;

    /** 未掌握错题条数 */
    private Integer wrongUnmasteredCount;

    /** 是否有测评数据（无则前端引导先去测评） */
    private Boolean hasAssessment;

    @Data
    public static class WeakPointVO {
        private Long pointId;
        private String tag;
        private String name;
        private Integer masteryLevel;
    }
}
