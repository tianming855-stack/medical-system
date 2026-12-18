package com.hospital.medical.ai;

/**
 * AI 能力抽象：本地规则引擎与远程大模型都实现该接口，
 * 上层只面向接口编程，替换实现不影响 Controller。
 */
public interface AiEngine {

    /** 引擎名称，会写入咨询日志，便于对比效果 */
    String name();

    /** 是否远程模型 */
    boolean remote();

    TriageResult triage(TriageRequest request);

    QaResult qa(QaRequest request);
}
