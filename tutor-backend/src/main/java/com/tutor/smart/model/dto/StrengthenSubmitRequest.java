package com.tutor.smart.model.dto;

import lombok.Data;
import java.util.List;

/**
 * 强化训练整组提交请求（服务端权威判分，前端 correct 字段仅供展示不被信任）
 */
@Data
public class StrengthenSubmitRequest {

    private Long batchId;

    private List<Item> questions;

    @Data
    public static class Item {
        private Long questionId;
        private String answer;
    }
}
