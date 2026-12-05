package com.tutor.smart.model.vo;

import lombok.Data;
import java.io.Serializable;

/**
 * 单主题测评结果视图
 */
@Data
public class ThemeResultVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String tag;

    private String name;

    /** 主题掌握度 0-100 */
    private Integer mastery;

    /** L1 入门 / L2 进阶 / L3 熟练 */
    private String level;

    private Integer correctCount;

    private Integer questionCount;
}
