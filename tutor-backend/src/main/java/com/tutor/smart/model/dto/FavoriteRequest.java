package com.tutor.smart.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 收藏切换请求（阶段7）
 */
@Data
public class FavoriteRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** problem / course / resource / knowledge_point */
    private String targetType;

    private Long targetId;

    private String remark;
}
