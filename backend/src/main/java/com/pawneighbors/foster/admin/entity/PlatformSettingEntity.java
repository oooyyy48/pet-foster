package com.pawneighbors.foster.admin.entity;

import java.time.LocalDateTime;

public record PlatformSettingEntity(long id, String settingKey, String settingValue, int version, LocalDateTime updatedAt) {
}
