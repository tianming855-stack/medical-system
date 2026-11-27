package com.hospital.medical.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hospital.medical.entity.DoctorSchedule;
import com.hospital.medical.exception.NoSourceException;
import com.hospital.medical.exception.ScheduleNotFoundException;
import com.hospital.medical.mapper.DoctorScheduleMapper;
import com.hospital.medical.service.ScheduleService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 排班服务实现：号源扣减依赖 Mapper 的条件更新，影响行数为 0 说明号已被抢完。
 */
@Service
public class ScheduleServiceImpl extends ServiceImpl<DoctorScheduleMapper, DoctorSchedule>
        implements ScheduleService {

    @Override
    public DoctorSchedule requireSchedule(Long doctorId, LocalDate workDate, Byte period) {
        LambdaQueryWrapper<DoctorSchedule> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DoctorSchedule::getDoctorId, doctorId)
               .eq(DoctorSchedule::getWorkDate, workDate)
               .eq(DoctorSchedule::getPeriod, period)
               .eq(DoctorSchedule::getStatus, (byte) 1);
        DoctorSchedule schedule = getOne(wrapper);
        if (schedule == null) {
            throw new ScheduleNotFoundException();
        }
        return schedule;
    }

    @Override
    public void deductSource(Long scheduleId) {
        int affected = baseMapper.deductSource(scheduleId);
        if (affected == 0) {
            throw new NoSourceException();
        }
    }

    @Override
    public void releaseSource(Long scheduleId) {
        baseMapper.releaseSource(scheduleId);
    }

    @Override
    public List<DoctorSchedule> listByDoctor(Long doctorId, LocalDate workDate) {
        LambdaQueryWrapper<DoctorSchedule> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(DoctorSchedule::getDoctorId, doctorId)
               .eq(workDate != null, DoctorSchedule::getWorkDate, workDate)
               .orderByAsc(DoctorSchedule::getWorkDate)
               .orderByAsc(DoctorSchedule::getPeriod);
        return list(wrapper);
    }
}
