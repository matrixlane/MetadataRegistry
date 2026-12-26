package io.github.matrixlane.metadataregistry.web.mcp.tool;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.ApiCodes;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.mcp.McpTool;
import io.github.matrixlane.metadataregistry.web.service.AssociationAnalyticsService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * {@code get-association-coverage}（add-mcp-association-analytics）：核心四实体标准关联覆盖率统计。
 */
@Component
public class GetAssociationCoverageTool implements McpTool {

    private static final List<String> ASSOCIATION_TYPES = List.of(
            "data-element-meaning",
            "data-element-domain",
            "data-element-concept-domain",
            "value-domain-meaning");

    private final AssociationAnalyticsService analyticsService;

    public GetAssociationCoverageTool(AssociationAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Override
    public String name() {
        return "get-association-coverage";
    }

    @Override
    public String title() {
        return "核心关联覆盖率统计";
    }

    @Override
    public String description() {
        return "统计数据元、数据元概念、概念域、值域四类核心标准关联的覆盖率（totalCount/linkedCount/unlinkedCount/"
                + "coverageRate/allLinked）。不传 associationType 时一次返回全部四类；支持按注册状态、机构、"
                + "命名空间、上下文过滤，及按 registrationStatus 分组。";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(Map.of(
                "associationType", ToolSchemas.enumProp(
                        "关联类型（缺省则统计全部四类）", ASSOCIATION_TYPES),
                "registrationStatus", ToolSchemas.stringProp("注册状态过滤（如 RECORDED, STANDARD, INCOMPLETE）"),
                "registrationAuthorityId", ToolSchemas.stringProp("注册机构 UUID"),
                "namespaceId", ToolSchemas.stringProp("命名空间 UUID"),
                "contextId", ToolSchemas.stringProp("上下文 UUID"),
                "groupBy", ToolSchemas.enumProp("分组维度（可选）", List.of("registrationStatus"))),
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
        String rawGroupBy = ToolArguments.str(arguments, "groupBy");
        boolean groupByStatus = false;
        if (rawGroupBy != null) {
            if ("registrationStatus".equalsIgnoreCase(rawGroupBy)) {
                groupByStatus = true;
            } else {
                throw new BusinessException(ApiCodes.VALIDATION_FAILED, "不支持的分组字段 groupBy：" + rawGroupBy);
            }
        }
        return analyticsService.getCoverage(
                type,
                ToolArguments.enumValue(RegistrationStatus.class, arguments, "registrationStatus"),
                ToolArguments.uuid(arguments, "registrationAuthorityId"),
                ToolArguments.uuid(arguments, "namespaceId"),
                ToolArguments.uuid(arguments, "contextId"),
                groupByStatus);
    }
}
