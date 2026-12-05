package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 题目实体
 */
@Data
@TableName("problem")
public class Problem implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String description;

    private String difficulty;

    private String tags;

    /** 通过次数（阶段5） */
    private Integer acceptedCount;

    /** 提交次数（阶段5） */
    private Integer submitCount;

    /** 时间限制 ms（阶段7） */
    private Integer timeLimitMs;

    /** 内存限制 MB（阶段7） */
    private Integer memoryLimitMb;

    private String inputCase;

    private String outputCase;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}