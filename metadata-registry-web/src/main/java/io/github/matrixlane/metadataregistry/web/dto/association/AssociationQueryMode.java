package io.github.matrixlane.metadataregistry.web.dto.association;

import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;

import java.util.Locale;

/**
 * 核心四实体关联明细查询模式（add-mcp-association-analytics）。
 */
public enum AssociationQueryMode {
    ALL,
    LINKED,
    UNLINKED,
    BY_SOURCE,
    BY_TARGET,
    CD_MISMATCH;

    public static AssociationQueryMode parseOrDefault(String raw, AssociationQueryMode defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ApiCodes.VALIDATION_FAILED, "未知的查询模式 mode：" + raw);
        }
    }
}
