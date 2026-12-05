package com.pawneighbors.foster.finance.mapper;

import java.math.BigDecimal;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface WalletAccountMapper {
    record WalletRow(long id, BigDecimal balance) {
    }

    @Select("SELECT id, balance FROM wallet_account WHERE account_id = #{accountId}")
    WalletRow find(long accountId);

    @Select("SELECT id, balance FROM wallet_account WHERE account_id = #{accountId} FOR UPDATE")
    WalletRow lock(long accountId);

    @Update("UPDATE wallet_account SET balance = #{balance} WHERE id = #{id}")
    int updateBalance(long id, BigDecimal balance);

    @Insert("INSERT INTO wallet_account (account_id) VALUES (#{accountId})")
    int insertForCustomer(long accountId);
}
