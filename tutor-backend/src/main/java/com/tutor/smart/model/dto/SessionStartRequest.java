package com.tutor.smart.model.dto;

import lombok.Data;

/**
 * 学习会话开始请求
 */
@Data
public class SessionStartRequest {

    /** roadmap / knowledge / practice / coding / assistant */
    private String sessionType;
}
