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
 * 药品库存变动流水表
 * </p>
 * 用于事务回滚后可追溯的库存审计：负数出库、正数入库。
 *
 * @author 田明
 * @since 2026-11-27
 */
@Getter
@Setter
@TableName("medicine_stock_log")
public class MedicineStockLog implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("medicine_id")
    private Long medicineId;

    /** 变动数量，负数出库 正数入库 */
    @TableField("change_qty")
    private Integer changeQty;

    /** 变动后库存 */
    @TableField("stock_after")
    private Integer stockAfter;

    /** 业务类型 REGISTER_PRESCRIBE / ROLLBACK */
    @TableField("biz_type")
    private String bizType;

    /** 关联业务单号 */
    @TableField("biz_no")
    private String bizNo;

    @TableField("created_time")
    private LocalDateTime createdTime;
}
