package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 学习会话实体（进入模块到离开的连续学习段）
 */
@Data
@TableName("study_session")
public class StudySession implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** roadmap / knowledge / practice / coding / assistant */
    private String sessionType;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    /** 时长（秒） */
    private Integer duration;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
