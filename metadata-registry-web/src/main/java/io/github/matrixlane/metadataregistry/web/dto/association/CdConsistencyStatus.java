package io.github.matrixlane.metadataregistry.web.dto.association;

import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;

import java.util.Locale;

/**
 * 数据元经 DEC → CD 与经 VD → CD 到达的概念域一致性状态（add-mcp-association-analytics）。
 */
public enum CdConsistencyStatus {
    CONSISTENT,
    MISMATCH,
    INCOMPLETE_CHAIN;

    public static String parseFilterOrDefault(String raw, String defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if ("ALL".equals(upper)) {
            return "ALL";
        }
        try {
            return valueOf(upper).name();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED,
                    "未知的一致性过滤条件 consistencyFilter：" + raw);
        }
    }
}
