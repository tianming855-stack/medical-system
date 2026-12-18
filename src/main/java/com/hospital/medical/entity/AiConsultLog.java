package com.hospital.medical.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * AI 咨询日志：记录每次分诊与问答，用于效果评估与合规审计。
 */
@Getter
@Setter
@TableName("ai_consult_log")
public class AiConsultLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** TRIAGE 分诊 / QA 问答 */
    @TableField("consult_type")
    private String consultType;

    @TableField("question")
    private String question;

    /** 答复摘要，只存结论不存全文，控制表体积 */
    @TableField("answer_summary")
    private String answerSummary;

    @TableField("department_name")
    private String departmentName;

    @TableField("confidence")
    private Double confidence;

    @TableField("engine")
    private String engine;

    @TableField("cost_ms")
    private Long costMs;

    @TableField("user_id")
    private Long userId;

    @TableField("user_name")
    private String userName;

    @TableField("created_time")
    private LocalDateTime createdTime;
}
