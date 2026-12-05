package com.pawneighbors.foster.admin.model;

import com.pawneighbors.foster.booking.model.CancellationRule;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.finance.model.Money;
import java.math.RoundingMode;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

public final class PlatformSettingValues {
    private PlatformSettingValues() {
    }

    public static JsonNode validate(PlatformSettingKey key, JsonNode value, int newVersion) {
        switch (key) {
            case ORDER_PAYMENT_TIMEOUT_MINUTES -> integer(value, 1440);
            case DEMO_TOPUP_MAX_AMOUNT -> {
                if (!value.isNumber()) {
                    throw invalid();
                }
                Money.positive(value.decimalValue());
            }
            case UPLOAD_LIMITS -> {
                fields(value, Set.of("imageMaxBytes", "videoMaxBytes", "documentMaxBytes", "maxFilesPerRecord"), Set.of());
                integer(value.path("imageMaxBytes"), 1_073_741_824);
                integer(value.path("videoMaxBytes"), 1_073_741_824);
                integer(value.path("documentMaxBytes"), 1_073_741_824);
                integer(value.path("maxFilesPerRecord"), 100);
            }
            case DEFAULT_CANCELLATION_RULE -> {
                fields(value, Set.of("beforeCheckInRatio", "afterCheckInRatio", "roundingMode"), Set.of("version"));
                var normalized = ((ObjectNode) value).deepCopy().put("version", newVersion);
                try {
                    var rule = CancellationRule.from(normalized);
                    if (rule.roundingMode() == RoundingMode.UNNECESSARY) {
                        throw invalid();
                    }
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    throw invalid();
                }
                return normalized;
            }
        }
        return value;
    }

    private static void fields(JsonNode value, Set<String> required, Set<String> optional) {
        if (!value.isObject() || required.stream().anyMatch(key -> !value.hasNonNull(key))
                || value.propertyNames().stream().anyMatch(key -> !required.contains(key) && !optional.contains(key))) {
            throw invalid();
        }
    }

    private static void integer(JsonNode value, int maximum) {
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < 1 || value.asInt() > maximum) {
            throw invalid();
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_REQUEST);
    }
}
