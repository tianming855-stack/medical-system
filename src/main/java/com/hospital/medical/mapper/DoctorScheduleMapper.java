package com.hospital.medical.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hospital.medical.entity.DoctorSchedule;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 医生排班号源 Mapper。
 * 号源扣减采用「条件更新 + 影响行数判定」，由数据库原子完成，
 * 并发下不会出现两个请求同时拿到最后一个号的情况。
 */
public interface DoctorScheduleMapper extends BaseMapper<DoctorSchedule> {

    /** 扣减 1 个号源：仅当剩余号源大于 0 且排班可预约时成功 */
    @Update("UPDATE doctor_schedule SET available_source = available_source - 1 "
            + "WHERE id = #{id} AND available_source > 0 AND status = 1")
    int deductSource(@Param("id") Long id);

    /** 回补 1 个号源：事务回滚或取消挂号时使用 */
    @Update("UPDATE doctor_schedule SET available_source = available_source + 1 "
            + "WHERE id = #{id} AND available_source < total_source")
    int releaseSource(@Param("id") Long id);
}
