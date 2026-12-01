package com.example.nosql.mapper;

import com.example.nosql.pojo.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户查询；作业 2 只需要按手机号查登录用户。
 */
@Mapper
public interface UserMapper {

    User selectByPhone(@Param("phone") String phone);
}
