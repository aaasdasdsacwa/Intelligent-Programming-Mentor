package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户收藏实体
 *
 * <p>注意：is_deleted 列保留以与其它表结构一致，但这里刻意不加 {@code @TableLogic}。
 * 表上有 (user_id, target_type, target_id) 唯一键，若取消收藏走逻辑删除，
 * 软删行仍占着唯一键，用户再次收藏同一目标时会撞 Duplicate entry。
 * 收藏是可反复开关的轻量数据，取消即物理删除才是正确语义。</p>
 */
@Data
@TableName("user_favorite")
public class UserFavorite implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** problem 编程题 / course 课程 / resource 资源 / knowledge_point 知识点 */
    private String targetType;

    private Long targetId;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Integer isDeleted;
}
