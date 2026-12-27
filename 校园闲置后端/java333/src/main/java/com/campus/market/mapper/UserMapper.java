package com.campus.market.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.campus.market.entity.User;
public interface UserMapper extends BaseMapper<User> {
    @org.apache.ibatis.annotations.Select("SELECT * FROM users WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    User findForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);
}
