package com.hospital.medical.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * 系统统一账号表：患者、医生、管理员共用一张表，靠 role 区分身份。
 * </p>
 *
 * @author 田明
 * @since 2026-11-27
 */
@Getter
@Setter
@TableName("sys_user")
public class SysUser implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 登录账号，全局唯一 */
    @TableField("username")
    private String username;

    /** 密码摘要，明文不落库 */
    @TableField("password")
    private String password;

    /** 角色 PATIENT / DOCTOR / ADMIN */
    @TableField("role")
    private String role;

    /** 业务主键：患者为 patient.id，医生为 doctor.id，管理员为空 */
    @TableField("ref_id")
    private Long refId;

    /** 展示用姓名 */
    @TableField("real_name")
    private String realName;

    /** 1 启用 0 停用 */
    @TableField("status")
    private Byte status;

    @TableField("create_time")
    private LocalDateTime createTime;
}
