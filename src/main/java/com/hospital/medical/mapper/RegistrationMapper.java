package com.hospital.medical.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.hospital.medical.entity.Registration;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hospital.medical.vo.RegistrationDetail;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * <p>
 * 挂号记录表 Mapper 接口
 * </p>
 *
 * @author 田明
 * @since 2026-11-13
 */
public interface RegistrationMapper extends BaseMapper<Registration> {

    /**
     * 挂号详情分页查询：关联患者、医生、科室三张表。
     * 科室名称由 doctor.department_id 关联得到，挂号表中未冗余存储。
     */
    IPage<RegistrationDetail> selectDetailPage(IPage<RegistrationDetail> page,
                                               @Param("patientName") String patientName,
                                               @Param("deptId") Long deptId,
                                               @Param("status") Byte status);

    /**
     * 统计同一患者在同一排班下的有效挂号数（待诊 0、就诊中 1）。
     * 用于在线挂号的重复挂号校验：同一时段同一医生只允许一个有效号。
     */
    @Select("SELECT COUNT(*) FROM registration "
            + "WHERE patient_id = #{patientId} AND schedule_id = #{scheduleId} AND status IN (0, 1)")
    int countActiveBySchedule(@Param("patientId") Long patientId, @Param("scheduleId") Long scheduleId);
}
