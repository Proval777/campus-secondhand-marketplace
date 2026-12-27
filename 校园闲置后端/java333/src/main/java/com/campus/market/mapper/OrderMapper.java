package com.campus.market.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.market.entity.Order;
import org.apache.ibatis.annotations.*;
public interface OrderMapper extends BaseMapper<Order> {
    @Select("SELECT * FROM orders WHERE id = #{id} FOR UPDATE")
    Order findForUpdate(@Param("id") Long id);
}
