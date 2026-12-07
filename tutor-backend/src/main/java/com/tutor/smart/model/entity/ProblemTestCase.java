package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("problem_test_case")
public class ProblemTestCase {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long problemId;
    private Integer caseOrder;
    private String inputCase;
    private String expectedOutput;
}
