package com.hospital.medical.vo;

import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 在线挂号请求：一次请求可同时下单处方明细。
 */
@Getter
@Setter
public class VisitRequest {

    private Long patientId;
    private Long doctorId;
    private LocalDate workDate;
    /** 时段 1上午 2下午 */
    private Byte period;
    /** 挂号类型 1普通 2专家 3急诊 */
    private Byte regType;

    /** 临床诊断，开方时必填 */
    private String diagnosis;
    /** 医嘱 */
    private String advice;
    /** 处方明细，可为空表示仅挂号 */
    private List<PrescriptionLine> items;
}
