package com.hospital.medical.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * 医生排班号源表
 * </p>
 * 一行表示某医生某天某个半天的出诊安排，available_source 为该时段剩余号源。
 *
 * @author 田明
 * @since 2026-11-27
 */
@Getter
@Setter
@TableName("doctor_schedule")
public class DoctorSchedule implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 医生，外键 */
    @TableField("doctor_id")
    private Long doctorId;

    /** 出诊日期 */
    @TableField("work_date")
    private LocalDate workDate;

    /** 时段 1上午 2下午 */
    @TableField("period")
    private Byte period;

    /** 放号总量 */
    @TableField("total_source")
    private Integer totalSource;

    /** 剩余号源 */
    @TableField("available_source")
    private Integer availableSource;

    /** 状态 1可预约 0停诊 */
    @TableField("status")
    private Byte status;

    @TableField("created_time")
    private LocalDateTime createdTime;
}
