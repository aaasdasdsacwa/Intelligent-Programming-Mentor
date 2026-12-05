package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 学习行为明细实体（掌握度重算与学习分析的数据源，阶段5消费）
 */
@Data
@TableName("learning_record")
public class LearningRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** learn 学习 / practice 练习 / code 编程 / assess 测评 */
    private String recordType;

    private Long knowledgePointId;

    private Long resourceId;

    private Long problemId;

    /** 时长（秒） */
    private Integer duration;

    private String content;

    private LocalDateTime recordTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
