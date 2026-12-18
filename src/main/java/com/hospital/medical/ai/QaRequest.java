package com.hospital.medical.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 健康问答请求。
 */
public class QaRequest {

    @NotBlank(message = "问题不能为空")
    @Size(max = 300, message = "问题不能超过 300 字")
    private String question;

    /** 可选会话标识，便于前端串联多轮提问 */
    private String sessionId;

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }
}
