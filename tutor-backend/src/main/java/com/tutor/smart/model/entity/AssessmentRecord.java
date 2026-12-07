package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 测评作答记录实体（answer_json 渐进追加，支持中断恢复；version 乐观锁）
 */
@Data
@TableName("assessment_record")
public class AssessmentRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long assessmentId;

    private Long userId;

    /** 总分 0-100，完成时写入 */
    private Integer score;

    /** 作答明细 JSON（渐进追加） */
    private String answerJson;

    /** 测评结果明细 JSON（各主题得分） */
    private String resultJson;

    /** 本次测评的评价摘要 */
    private String summary;

    /** 用时（秒） */
    private Integer duration;

    /** 0 进行中 / 1 已完成 / 2 已放弃 */
    private Integer status;

    /** 乐观锁版本号 */
    @Version
    private Integer version;

    /** 起始难度快照 easy/medium/hard */
    private String startLevel;

    /** 测评语言快照 java/python/cpp/go/javascript */
    private String language;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
