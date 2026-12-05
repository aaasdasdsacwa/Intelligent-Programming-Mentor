package com.tutor.smart.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

/**
 * SSE 推送工具（阶段6）
 *
 * <p>大模型的 token 里常含换行（Markdown 段落、代码块），而 SSE 的 {@code data:} 行以换行分隔，
 * 直接发送会被拆成多行、前端按行解析时丢掉换行，Markdown 排版塌陷。
 * 这里统一把 token 编码成 JSON 字符串字面量（换行转义成 \n），前端 JSON.parse 还原。
 */
public class SseUtils {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private SseUtils() {
    }

    /**
     * 推送一个内容 token（JSON 字符串字面量编码）
     */
    public static void sendToken(SseEmitter emitter, String token) throws IOException {
        emitter.send(SseEmitter.event().data(encode(token)));
    }

    /**
     * 推送一个具名事件（payload 序列化为 JSON 单行）
     */
    public static void sendEvent(SseEmitter emitter, String eventName, Object payload) throws IOException {
        emitter.send(SseEmitter.event().name(eventName).data(encode(payload)));
    }

    private static String encode(Object payload) {
        try {
            return OBJECT_MAPPER.writeValueAsString(payload);
        } catch (Exception e) {
            // 字符串与简单 POJO 不会走到这里；真出错时退化为空串，保证长连接不中断
            return "\"\"";
        }
    }
}
