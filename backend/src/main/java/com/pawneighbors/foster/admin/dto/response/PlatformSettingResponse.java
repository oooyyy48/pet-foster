package com.pawneighbors.foster.admin.dto.response;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record PlatformSettingResponse(String key, JsonNode value, int version, Instant updatedAt) {
}
