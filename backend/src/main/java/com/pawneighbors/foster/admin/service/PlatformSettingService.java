package com.pawneighbors.foster.admin.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.dto.request.UpdateSettingRequest;
import com.pawneighbors.foster.admin.dto.response.PlatformSettingResponse;
import com.pawneighbors.foster.admin.entity.PlatformSettingEntity;
import com.pawneighbors.foster.admin.mapper.PlatformSettingMapper;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.model.PlatformSettingValues;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class PlatformSettingService {
    private final PlatformSettingMapper settings;
    private final ObjectMapper json;
    private final AdminAuditService audit;

    public PlatformSettingService(PlatformSettingMapper settings, ObjectMapper json, AdminAuditService audit) {
        this.settings = settings;
        this.json = json;
        this.audit = audit;
    }

    public JsonNode get(PlatformSettingKey key) {
        var setting = settings.find(key);
        if (setting == null) {
            throw new IllegalStateException("Missing platform setting " + key);
        }
        return json.readTree(setting.settingValue());
    }

    public List<PlatformSettingResponse> findAll() {
        return settings.findAll().stream().map(this::response).toList();
    }

    @Transactional
    public PlatformSettingResponse update(CurrentActor actor, PlatformSettingKey key, UpdateSettingRequest request) {
        actor.requireRole(AccountRole.ADMIN);
        var current = settings.lock(key);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (current.version() != request.version() || current.version() == Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.SETTING_VERSION_CONFLICT);
        }
        int nextVersion = current.version() + 1;
        var value = PlatformSettingValues.validate(key, request.value(), nextVersion);
        if (settings.update(current.id(), current.version(), value.toString(), actor.id()) != 1) {
            throw new BusinessException(ErrorCode.SETTING_VERSION_CONFLICT);
        }
        var change = json.createObjectNode().put("key", key.name())
                .put("fromVersion", current.version()).put("toVersion", nextVersion);
        change.set("before", json.readTree(current.settingValue()));
        change.set("after", value);
        audit.append(actor, "PLATFORM_SETTING_UPDATED", "PLATFORM_SETTING", current.id(), request.reason(), change);
        return response(settings.find(key));
    }

    private PlatformSettingResponse response(PlatformSettingEntity setting) {
        return new PlatformSettingResponse(setting.settingKey(), json.readTree(setting.settingValue()),
                setting.version(), setting.updatedAt().toInstant(ZoneOffset.UTC));
    }
}
