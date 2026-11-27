package com.hospital.medical.exception;

/**
 * 药品库存不足异常：在事务内抛出，触发整个开方流程回滚。
 */
public class StockInsufficientException extends BizException {

    public StockInsufficientException(String medicineName, int stock, int required) {
        super(409, String.format("药品【%s】库存不足：当前库存 %d，本次需要 %d，请调整处方或联系药房补货",
                medicineName, stock, required));
    }
}
