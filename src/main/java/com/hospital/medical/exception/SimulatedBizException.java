package com.hospital.medical.exception;

/**
 * 模拟异常：用于实验三手动验证声明式事务的回滚效果。
 * 场景模拟"药房发药接口超时"，此时号源、挂号、处方、库存均已写入，
 * 抛出后应全部撤销。
 */
public class SimulatedBizException extends BizException {

    public SimulatedBizException() {
        super(503, "模拟药房发药接口超时，挂号与处方流水已撤销");
    }
}
