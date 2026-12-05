package com.pawneighbors.foster.community.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.community.mapper.FavoriteMapper;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FavoriteService {
    private final FavoriteMapper favorites;
    private final InstitutionSearchService catalog;

    public FavoriteService(FavoriteMapper favorites, InstitutionSearchService catalog) {
        this.favorites = favorites;
        this.catalog = catalog;
    }

    public PageResult<FavoriteMapper.Item> list(CurrentActor actor, long page, long pageSize) {
        actor.requireRole(AccountRole.CUSTOMER);
        var result = favorites.list(new Page<>(page, pageSize), actor.id());
        return new PageResult<>(result.getRecords(), result.getTotal(), page, pageSize);
    }

    @Transactional
    public void add(CurrentActor actor, long institutionId) {
        actor.requireRole(AccountRole.CUSTOMER);
        catalog.requirePublicInstitution(institutionId);
        favorites.save(actor.id(), institutionId);
    }

    public void remove(CurrentActor actor, long institutionId) {
        actor.requireRole(AccountRole.CUSTOMER);
        favorites.remove(actor.id(), institutionId);
    }
}
