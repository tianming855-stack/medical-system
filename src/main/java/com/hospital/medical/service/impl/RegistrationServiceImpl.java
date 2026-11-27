package com.hospital.medical.service.impl;

import com.hospital.medical.entity.Registration;
import com.hospital.medical.mapper.RegistrationMapper;
import com.hospital.medical.service.RegistrationService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * 挂号记录服务实现。
 *
 * @author 田明
 * @since 2026-11-13
 */
@Service
public class RegistrationServiceImpl extends ServiceImpl<RegistrationMapper, Registration> implements RegistrationService {

    @Override
    public int countActiveBySchedule(Long patientId, Long scheduleId) {
        return baseMapper.countActiveBySchedule(patientId, scheduleId);
    }
}
