package com.hospital.medical.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hospital.medical.entity.DoctorSchedule;
import java.time.LocalDate;
import java.util.List;

/**
 * 医生排班服务：只负责排班查询与号源增减，不参与挂号落库，
 * 由业务编排层组合使用，保证单一职责。
 */
public interface ScheduleService extends IService<DoctorSchedule> {

    /** 查询指定医生某天某时段的排班，不存在时抛 ScheduleNotFoundException */
    DoctorSchedule requireSchedule(Long doctorId, LocalDate workDate, Byte period);

    /** 扣减 1 个号源，号源为 0 时抛 NoSourceException */
    void deductSource(Long scheduleId);

    /** 回补号源（取消挂号、事务补偿时使用） */
    void releaseSource(Long scheduleId);

    /** 列出医生某天的全部排班，供前端选择时段 */
    List<DoctorSchedule> listByDoctor(Long doctorId, LocalDate workDate);
}
