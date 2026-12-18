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
 * 医疗文件表：只存元信息与相对路径，二进制落在服务器文件系统。
 * 数据库存路径而不是存 BLOB，是为了避免大字段拖慢业务表、也便于接对象存储。
 */
@Getter
@Setter
@TableName("medical_file")
public class MedicalFile implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 文件业务编号，对外展示用 */
    @TableField("file_no")
    private String fileNo;

    /** 上传时的原始文件名，仅作展示，不参与落盘 */
    @TableField("original_name")
    private String originalName;

    /** 落盘文件名（UUID + 扩展名），避免重名与路径穿越 */
    @TableField("stored_name")
    private String storedName;

    /** 相对路径，例如 2026/12/18/xxx.png */
    @TableField("file_path")
    private String filePath;

    /** 对外访问地址，例如 /files/2026/12/18/xxx.png */
    @TableField("file_url")
    private String fileUrl;

    /** 业务类型：IMAGING 医学影像 / PRESCRIPTION 处方图片 */
    @TableField("biz_type")
    private String bizType;

    /** 关联业务主键，例如挂号单或处方主键，可为空 */
    @TableField("biz_id")
    private Long bizId;

    @TableField("content_type")
    private String contentType;

    @TableField("file_size")
    private Long fileSize;

    /** SHA-256，用于去重与完整性校验 */
    @TableField("sha256")
    private String sha256;

    @TableField("uploader_id")
    private Long uploaderId;

    @TableField("uploader_name")
    private String uploaderName;

    /** 1 有效 0 已删除 */
    @TableField("status")
    private Byte status;

    @TableField("created_time")
    private LocalDateTime createdTime;
}
