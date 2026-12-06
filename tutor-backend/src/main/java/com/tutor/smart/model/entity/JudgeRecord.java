package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 判题明细实体（一次提交对应多个测试点）
 */
@Data
@TableName("judge_record")
public class JudgeRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long submissionId;

    /** 测试点序号，从 1 开始 */
    private Integer testcaseNo;

    private Integer testcaseTotal;

    @TableField("is_hidden")
    private Boolean hidden;

    private String input;

    private String expected;

    private String actual;

    /** 0 AC / 1 WA / 2 CE / 3 RE / 4 TLE */
    private Integer status;

    private String errorMsg;

    private Long timeMs;

    private Long memoryKb;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
