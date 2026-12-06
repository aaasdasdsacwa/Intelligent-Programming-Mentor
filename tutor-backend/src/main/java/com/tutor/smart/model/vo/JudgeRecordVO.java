package com.tutor.smart.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 判题明细视图（阶段7）
 */
@Data
public class JudgeRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Integer testcaseNo;

    private Integer testcaseTotal;

    /** 当前查看者只能看到测试点的状态与耗时。 */
    private Boolean hidden;

    private String input;

    private String expected;

    private String actual;

    /** 0 AC / 1 WA / 2 CE / 3 RE / 4 TLE */
    private Integer status;

    /** 状态中文文案，前端直接展示 */
    private String statusText;

    private String errorMsg;

    private Long timeMs;

    private Long memoryKb;
}
