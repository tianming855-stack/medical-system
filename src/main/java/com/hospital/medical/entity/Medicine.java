package com.hospital.medical.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * <p>
 * 药品库存表
 * </p>
 * stock 为当前库存，开方时按 quantity 扣减，扣减条件由 Mapper 的条件更新保证。
 *
 * @author 田明
 * @since 2026-11-27
 */
@Getter
@Setter
@TableName("medicine")
public class Medicine implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 药品编码，业务唯一标识 */
    @TableField("medicine_no")
    private String medicineNo;

    @TableField("name")
    private String name;

    @TableField("spec")
    private String spec;

    @TableField("unit")
    private String unit;

    @TableField("unit_price")
    private BigDecimal unitPrice;

    /** 当前库存 */
    @TableField("stock")
    private Integer stock;

    /** 安全库存下限 */
    @TableField("safety_stock")
    private Integer safetyStock;

    /** 状态 1可用 0停用 */
    @TableField("status")
    private Byte status;

    @TableField("created_time")
    private LocalDateTime createdTime;
}
