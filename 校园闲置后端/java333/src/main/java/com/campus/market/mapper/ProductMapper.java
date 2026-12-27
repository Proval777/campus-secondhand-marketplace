package com.campus.market.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.market.entity.Product;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;

public interface ProductMapper extends BaseMapper<Product> {
    @Select("SELECT * FROM products WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Product findForUpdate(@Param("id") Long id);

    @Update("UPDATE products SET status = CASE WHEN stock = #{quantity} THEN 'SOLD' ELSE status END, " +
            "stock = stock - #{quantity}, version = version + 1 " +
            "WHERE id = #{id} AND deleted = 0 AND status = 'ON_SALE' AND stock >= #{quantity}")
    int deductStock(@Param("id") Long id, @Param("quantity") int quantity);

    @Update("UPDATE products SET status = CASE WHEN status = 'SOLD' THEN 'ON_SALE' ELSE status END, " +
            "stock = stock + #{quantity}, version = version + 1 " +
            "WHERE id = #{id} AND deleted = 0")
    int restoreStock(@Param("id") Long id, @Param("quantity") int quantity);

    @Update("UPDATE products SET sold_count = GREATEST(0, sold_count + #{quantity}) WHERE id = #{id}")
    int changeSoldCount(@Param("id") Long id, @Param("quantity") int quantity);

    @Update("UPDATE products SET view_count = COALESCE(view_count, 0) + 1 WHERE id = #{id} AND deleted = 0")
    int incrementViewCount(@Param("id") Long id);
}
