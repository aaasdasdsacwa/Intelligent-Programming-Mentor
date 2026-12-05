package com.tutor.smart.model.dto;

import lombok.Data;

/**
 * 错题再练请求
 */
@Data
public class WrongRetryRequest {

    /** 错题本记录 id */
    private Long id;

    /** 作答内容 */
    private String answer;
}
