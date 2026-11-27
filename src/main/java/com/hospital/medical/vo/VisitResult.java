package com.hospital.medical.vo;

import java.time.LocalDate;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 在线挂号结果：返回挂号单号、处方单号、号源余量与库存变动摘要。
 */
@Getter
@Setter
public class VisitResult {

    private String regNo;
    private String prescNo;
    private Long registrationId;
    private Long scheduleId;
    private Integer availableSource;
    private String patientName;
    private String doctorName;
    private LocalDate workDate;
    private Byte period;
    /** 每行药品库存变动说明，例如「阿莫西林胶囊 -2（剩余 98）」 */
    private List<String> stockChanges;
}
