package com.hospital.medical.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hospital.medical.entity.Medicine;

/**
 * 药品库存服务：只负责库存查询与扣减，扣减成功写入库存流水。
 */
public interface MedicineService extends IService<Medicine> {

    /**
     * 扣减库存，失败抛 StockInsufficientException。
     *
     * @param medicineId 药品主键
     * @param quantity   扣减数量
     * @param bizNo      关联业务单号（挂号单号），用于流水追溯
     */
    void deductStock(Long medicineId, Integer quantity, String bizNo);
}
