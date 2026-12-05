package com.pawneighbors.foster.admin.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SiteOwnerMapper {
    @Select("SELECT account_id FROM site_owner WHERE id = 1")
    Long accountId();

    @Insert("INSERT INTO site_owner (id, account_id) VALUES (1, #{accountId}) ON DUPLICATE KEY UPDATE id = site_owner.id")
    void bind(long accountId);
}
