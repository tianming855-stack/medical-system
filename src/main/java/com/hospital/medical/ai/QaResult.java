package com.hospital.medical.ai;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 健康问答结果。
 */
@Getter
@Setter
public class QaResult {

    private String answer;
    /** 命中的知识库主题，未命中返回“通用建议” */
    private String topic;
    /** 追问引导，前端渲染成快捷气泡 */
    private List<String> relatedQuestions;
    private String engine;
    private String disclaimer;
}
