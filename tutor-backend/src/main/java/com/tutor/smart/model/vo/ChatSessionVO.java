package com.tutor.smart.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 会话列表项
 */
@Data
public class ChatSessionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** general / tutor / code_review */
    private String sessionType;

    /** guide / explain / challenge */
    private String tutorMode;

    private String title;

    private Long problemId;

    /** 会话内消息条数（用户 + AI） */
    private Integer messageCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime lastActiveTime;
}
