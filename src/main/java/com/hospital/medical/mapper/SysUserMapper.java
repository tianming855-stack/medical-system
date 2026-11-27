package com.hospital.medical.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hospital.medical.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统账号 Mapper，登录校验与账号查询使用。
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
