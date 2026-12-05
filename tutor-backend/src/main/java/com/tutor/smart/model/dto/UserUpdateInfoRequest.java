package com.tutor.smart.model.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 修改个人资料请求（阶段7）
 */
@Data
public class UserUpdateInfoRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private String nickname;

    /** 头像 URL，传空字符串表示清空 */
    private String avatar;
}
