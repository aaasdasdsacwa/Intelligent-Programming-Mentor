package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 测评题库实体（自带题目内容：选择/判断/简答）
 */
@Data
@TableName("assessment_question")
public class AssessmentQuestion implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long assessmentId;

    /** choice 选择 / judge 判断 / short_answer 简答 */
    private String type;

    /** 主题 tag，如 java-basics */
    private String theme;

    /** 主题展示名，如 Java基础 */
    private String themeName;

    /** 题目所属语言 java/python/cpp/go/javascript */
    private String language;

    /** easy / medium / hard */
    private String difficulty;

    private String stem;

    private String optionA;

    private String optionB;

    private String optionC;

    private String optionD;

    /** 选择 A-D / 判断 T-F / 简答参考答案要点 */
    private String correctAnswer;

    /** 简答降级判分关键词（分号分隔） */
    private String referenceKeywords;

    private String analysis;

    /** 知识点 tag（阶段3建 knowledge_point 前的过渡字段） */
    private String knowledgeTag;

    /** 知识点 ID（阶段3追加） */
    private Long knowledgePointId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    @TableLogic
    private Integer isDeleted;
}
