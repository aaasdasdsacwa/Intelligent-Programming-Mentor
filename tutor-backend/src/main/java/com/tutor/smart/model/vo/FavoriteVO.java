package com.tutor.smart.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 收藏条目视图（title/subTitle/link 由后端按 targetType 回填，前端不再各自拼跳转）
 */
@Data
public class FavoriteVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** problem / course / resource / knowledge_point */
    private String targetType;

    private Long targetId;

    private String remark;

    /** 目标标题，目标已被删除时为"（已失效）" */
    private String title;

    /** 副标题：题目难度、课程难度、资源类型等 */
    private String subTitle;

    /** 前端跳转路由 */
    private String link;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
