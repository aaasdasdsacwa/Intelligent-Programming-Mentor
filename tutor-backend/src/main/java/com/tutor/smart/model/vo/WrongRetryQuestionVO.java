package com.tutor.smart.model.vo;

import lombok.Data;
import java.util.List;

/**
 * 错题再练取题 VO（完整题干与选项，不含答案）
 */
@Data
public class WrongRetryQuestionVO {

    /** 错题本记录 id */
    private Long id;

    /** choice/judge/short_answer */
    private String type;

    /** 完整题干 */
    private String stem;

    /** 选项（选择 A-D / 判断 正确-错误；简答为 null） */
    private List<String> options;
}
