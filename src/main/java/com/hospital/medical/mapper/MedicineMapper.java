package com.hospital.medical.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hospital.medical.entity.Medicine;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 药品库存 Mapper。
 * 库存扣减同样使用条件更新（stock >= quantity），是防止超卖的最后一道防线。
 */
public interface MedicineMapper extends BaseMapper<Medicine> {

    /** 按数量扣减库存：库存不足时影响行数为 0，由上层抛业务异常 */
    @Update("UPDATE medicine SET stock = stock - #{quantity} "
            + "WHERE id = #{id} AND stock >= #{quantity} AND status = 1")
    int deductStock(@Param("id") Long id, @Param("quantity") Integer quantity);

    /** 回补库存：事务回滚或退药时使用 */
    @Update("UPDATE medicine SET stock = stock + #{quantity} WHERE id = #{id}")
    int releaseStock(@Param("id") Long id, @Param("quantity") Integer quantity);

    /** 查询当前库存，用于流水记录 */
    @Select("SELECT stock FROM medicine WHERE id = #{id}")
    Integer selectStock(@Param("id") Long id);
}
