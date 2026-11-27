package com.hospital.medical.service.biz;

import com.hospital.medical.vo.VisitRequest;
import com.hospital.medical.vo.VisitResult;

/**
 * 挂号业务编排接口（应用服务层）。
 * 只做流程编排，本身不含 SQL：号源由 ScheduleService 管、挂号由 RegistrationService 管、
 * 处方由 PrescriptionService 管、库存由 MedicineService 管，四者通过本层组合。
 */
public interface VisitBizService {

    /** 仅挂号（校验排班、重复挂号、扣号源） */
    VisitResult registerOnly(VisitRequest request);

    /** 挂号 + 开方 + 扣库存，三步同一事务，任一步失败整体回滚 */
    VisitResult registerWithPrescription(VisitRequest request);

    /** 在完整流程末尾人为抛异常，用于验证声明式事务的回滚效果 */
    VisitResult simulateRollback(VisitRequest request);
}
