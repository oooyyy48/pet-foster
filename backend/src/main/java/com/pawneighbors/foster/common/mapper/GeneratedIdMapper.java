package com.pawneighbors.foster.common.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface GeneratedIdMapper {
    @Select("SELECT LAST_INSERT_ID()")
    long lastInsertId();
}
