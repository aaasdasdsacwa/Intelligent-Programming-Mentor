package com.tutor.smart.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("strengthen_batch")
public class StrengthenBatch {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String questionsJson;
    private String answersJson;
    private String resultJson;
}
