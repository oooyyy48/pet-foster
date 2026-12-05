package com.pawneighbors.foster.account.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.dto.response.AdminAccountResponse;
import com.pawneighbors.foster.account.mapper.AdminAccountQueryMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;

@Service
public class AdminAccountQueryService {
    private final AdminAccountQueryMapper queries;

    public AdminAccountQueryService(AdminAccountQueryMapper queries) {
        this.queries = queries;
    }

    public PageResult<AdminAccountResponse> list(CurrentActor actor, AccountRole role, AccountStatus status,
                                                 String keyword, long page, long pageSize) {
        actor.requireRole(AccountRole.ADMIN);
        String pattern = keyword == null || keyword.isBlank() ? null
                : "%" + keyword.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var results = queries.list(new Page<>(page, pageSize), role, status, pattern);
        return new PageResult<>(results.getRecords().stream().map(AdminAccountQueryMapper.Row::response).toList(),
                results.getTotal(), page, pageSize);
    }
}
