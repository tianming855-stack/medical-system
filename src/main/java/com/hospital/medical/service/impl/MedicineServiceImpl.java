package com.hospital.medical.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hospital.medical.entity.Medicine;
import com.hospital.medical.entity.MedicineStockLog;
import com.hospital.medical.exception.BizException;
import com.hospital.medical.exception.StockInsufficientException;
import com.hospital.medical.mapper.MedicineMapper;
import com.hospital.medical.mapper.MedicineStockLogMapper;
import com.hospital.medical.service.MedicineService;
import jakarta.annotation.Resource;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/**
 * 药品库存服务实现。
 * 扣减使用条件更新（stock >= quantity），并发下不会扣成负数；
 * 影响行数为 0 时说明库存不足，抛出业务异常让上层事务回滚。
 */
@Service
public class MedicineServiceImpl extends ServiceImpl<MedicineMapper, Medicine>
        implements MedicineService {

    @Resource
    private MedicineStockLogMapper stockLogMapper;

    @Override
    public void deductStock(Long medicineId, Integer quantity, String bizNo) {
        if (quantity == null || quantity <= 0) {
            throw new BizException(400, "药品数量必须大于 0");
        }
        Medicine medicine = getById(medicineId);
        if (medicine == null) {
            throw new BizException(404, "药品不存在，无法开方");
        }
        int affected = baseMapper.deductStock(medicineId, quantity);
        if (affected == 0) {
            // 条件更新未命中：库存不足或药品已停用
            throw new StockInsufficientException(medicine.getName(), medicine.getStock(), quantity);
        }
        MedicineStockLog log = new MedicineStockLog();
        log.setMedicineId(medicineId);
        log.setChangeQty(-quantity);
        log.setStockAfter(baseMapper.selectStock(medicineId));
        log.setBizType("REGISTER_PRESCRIBE");
        log.setBizNo(bizNo);
        log.setCreatedTime(LocalDateTime.now());
        stockLogMapper.insert(log);
    }
}
