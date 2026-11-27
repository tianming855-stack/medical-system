package com.hospital.medical.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 处方明细请求行：药品 + 数量 + 用法。
 */
@Getter
@Setter
public class PrescriptionLine {

    private Long medicineId;
    private Integer quantity;
    private String dosage;
    private String usageMethod;
}
