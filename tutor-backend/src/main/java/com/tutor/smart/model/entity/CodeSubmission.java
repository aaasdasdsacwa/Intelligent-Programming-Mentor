package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 代码提交汇总快照实体（阶段7 由 question_submit 更名而来，列不变）
 * 逐测试点的判题过程拆至 {@link JudgeRecord}
 */
@Data
@TableName("code_submission")
public class CodeSubmission implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private String language;

    private String code;

    /** 0 AC / 1 WA / 2 CE / 3 RE / 4 TLE */
    private Integer status;

    private String errorMsg;

    private Long runTime;

    private Long problemId;

    private Long userId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
