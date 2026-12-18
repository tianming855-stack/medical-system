package com.hospital.medical.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hospital.medical.entity.MedicalFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 医疗文件元信息 Mapper。
 */
@Mapper
public interface MedicalFileMapper extends BaseMapper<MedicalFile> {
}
