package com.pawneighbors.foster.institution.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.mapper.ServicePackageMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicePackageService {
    private final InstitutionAccess access;
    private final ServicePackageMapper packages;
    private final GeneratedIdMapper ids;

    public ServicePackageService(InstitutionAccess access, ServicePackageMapper packages, GeneratedIdMapper ids) {
        this.access = access;
        this.packages = packages;
        this.ids = ids;
    }

    public PageResult<ServicePackageResponse> list(CurrentActor actor, long page, long size) {
        var result = packages.list(new Page<>(page, size), access.getOwned(actor).id());
        return new PageResult<>(result.getRecords().stream().map(ServicePackageEntity::toResponse).toList(),
                result.getTotal(), page, size);
    }

    public ServicePackageResponse get(CurrentActor actor, long id) {
        return requirePresent(packages.findOwned(access.getOwned(actor).id(), id)).toResponse();
    }

    @Transactional
    public ServicePackageResponse create(CurrentActor actor, ServicePackageRequest request) {
        var institution = access.lockOwned(actor);
        packages.insert(institution.id(), request);
        return packages.findOwned(institution.id(), ids.lastInsertId()).toResponse();
    }

    @Transactional
    public ServicePackageResponse update(CurrentActor actor, long id, ServicePackageRequest request) {
        var institution = access.lockOwned(actor);
        requirePresent(packages.lockOwned(institution.id(), id));
        packages.update(id, request);
        return packages.findOwned(institution.id(), id).toResponse();
    }

    @Transactional
    public ServicePackageResponse setStatus(CurrentActor actor, long id, ServiceStatus status) {
        var institution = access.lockOwned(actor);
        var service = requirePresent(packages.lockOwned(institution.id(), id));
        if (status == ServiceStatus.ACTIVE
                && (institution.status() != InstitutionStatus.APPROVED || service.nightlyPrice().signum() <= 0)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (service.status() != status) {
            packages.changeStatus(id, status);
        }
        return packages.findOwned(institution.id(), id).toResponse();
    }

    private ServicePackageEntity requirePresent(ServicePackageEntity service) {
        if (service == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return service;
    }
}
