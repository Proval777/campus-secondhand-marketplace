package com.campus.market.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.market.entity.CartItem;
import org.apache.ibatis.annotations.*;
import java.util.List;
public interface CartItemMapper extends BaseMapper<CartItem> {
    @Select({"<script>SELECT * FROM cart_items WHERE user_id = #{userId} AND id IN",
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
            "ORDER BY id FOR UPDATE</script>"})
    List<CartItem> lockOwned(@Param("userId") Long userId, @Param("ids") List<Long> ids);
}
