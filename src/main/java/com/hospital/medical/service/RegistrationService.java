package com.hospital.medical.service;

import com.hospital.medical.entity.Registration;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 挂号记录服务：负责挂号的重复性校验与落库，不处理排班与库存。
 *
 * @author 田明
 * @since 2026-11-13
 */
public interface RegistrationService extends IService<Registration> {

    /** 统计同一患者在同一排班下的有效挂号数，用于重复挂号校验 */
    int countActiveBySchedule(Long patientId, Long scheduleId);
}
