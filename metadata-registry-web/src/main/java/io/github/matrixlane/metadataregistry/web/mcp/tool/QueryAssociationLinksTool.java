package io.github.matrixlane.metadataregistry.web.mcp.tool;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.common.PageResponse;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationQueryMode;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.mcp.McpTool;
import io.github.matrixlane.metadataregistry.web.service.AssociationAnalyticsService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * {@code query-association-links}（add-mcp-association-analytics）：
 * 核心四实体关联明细钻取与多跳概念域一致性核查。
 */
@Component
public class QueryAssociationLinksTool implements McpTool {

    private static final List<String> ASSOCIATION_TYPES = List.of(
            "data-element-meaning",
            "data-element-domain",
            "data-element-concept-domain",
            "value-domain-meaning");

    private static final List<String> MODES = List.of(
            "ALL", "LINKED", "UNLINKED", "BY_SOURCE", "BY_TARGET", "CD_MISMATCH");

    private static final List<String> CONSISTENCY_FILTERS = List.of(
            "MISMATCH", "INCOMPLETE_CHAIN", "CONSISTENT", "ALL");

    private final AssociationAnalyticsService analyticsService;

    public QueryAssociationLinksTool(AssociationAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Override
    public String name() {
        return "query-association-links";
    }

    @Override
    public String title() {
        return "关联明细与链路核查";
    }

    @Override
    public String description() {
        return "分页钻取核心四实体标准关联明细：支持查全部(ALL)/已关联(LINKED)/未关联(UNLINKED)/按源查(BY_SOURCE)/"
                + "按目标反查(BY_TARGET)，以及多跳概念域一致性核查(CD_MISMATCH：比对 DataElement 经 DEC→CD 与 VD→CD)。";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(Map.ofEntries(
                Map.entry("associationType", ToolSchemas.enumProp(
                        "关联类型（mode 非 CD_MISMATCH 时必填）", ASSOCIATION_TYPES)),
                Map.entry("mode", ToolSchemas.enumProp("查询模式（默认 ALL）", MODES)),
                Map.entry("sourceId", ToolSchemas.stringProp("源条目 UUID（BY_SOURCE 模式必填）")),
                Map.entry("targetId", ToolSchemas.stringProp("目标条目 UUID（BY_TARGET 模式必填）")),
                Map.entry("consistencyFilter", ToolSchemas.enumProp(
                        "CD_MISMATCH 模式下的状态过滤（默认 MISMATCH）", CONSISTENCY_FILTERS)),
                Map.entry("q", ToolSchemas.stringProp("关键词过滤（指称/定义/标识符）")),
                Map.entry("registrationStatus", ToolSchemas.stringProp("注册状态过滤")),
                Map.entry("registrationAuthorityId", ToolSchemas.stringProp("注册机构 UUID")),
                Map.entry("namespaceId", ToolSchemas.stringProp("命名空间 UUID")),
                Map.entry("contextId", ToolSchemas.stringProp("上下文 UUID")),
                Map.entry("page", ToolSchemas.integerProp("页码（从 0 起，默认 0）", 0, 100_000)),
                Map.entry("size", ToolSchemas.integerProp("每页条数（默认 20，上限 100）", 1, 100))),
                null);
    }

    @Override
    public Object handle(Map<String, Object> arguments) {
        String rawType = ToolArguments.str(arguments, "associationType");
        StandardAssociationType type = null;
        if (rawType != null) {
            try {
                type = StandardAssociationType.fromPath(rawType);
            } catch (BusinessException e) {
                throw new BusinessException(ApiCodes.VALIDATION_FAILED, e.getMessage());
            }
        }
        AssociationQueryMode mode = AssociationQueryMode.parseOrDefault(
                ToolArguments.str(arguments, "mode"), AssociationQueryMode.ALL);
        int page = ToolArguments.intInRange(arguments, "page", 0, 100_000, 0);
        int size = ToolArguments.intInRange(arguments, "size", 1, 100, 20);

        return PageResponse.of(analyticsService.queryLinks(
                type,
                mode,
                ToolArguments.uuid(arguments, "sourceId"),
                ToolArguments.uuid(arguments, "targetId"),
                ToolArguments.str(arguments, "consistencyFilter"),
                ToolArguments.str(arguments, "q"),
                ToolArguments.enumValue(RegistrationStatus.class, arguments, "registrationStatus"),
                ToolArguments.uuid(arguments, "registrationAuthorityId"),
                ToolArguments.uuid(arguments, "namespaceId"),
                ToolArguments.uuid(arguments, "contextId"),
                PageRequest.of(page, size)));
    }
}
