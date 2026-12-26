package io.github.matrixlane.metadataregistry.web.mcp.tool;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.matrixlane.metadataregistry.web.dto.administereditem.AdministeredItemResponse;
import io.github.matrixlane.metadataregistry.web.dto.association.ItemAssociationsSummary;
import io.github.matrixlane.metadataregistry.web.mcp.McpTool;
import io.github.matrixlane.metadataregistry.web.service.AssociationAnalyticsService;
import io.github.matrixlane.metadataregistry.web.service.MetadataSearchService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static io.github.matrixlane.metadataregistry.web.mcp.tool.ToolArguments.requiredUuid;

/**
 * {@code get-item-detail}（add-mcp-server-support / add-mcp-association-analytics）：
 * 条目详情（受管链完整视图：标识、版本、注册状态 + 指称）；核心四实体额外附带 {@code associations}。
 */
@Component
public class GetItemDetailTool implements McpTool {

    private final MetadataSearchService searchService;
    private final AssociationAnalyticsService analyticsService;
    private final ObjectMapper objectMapper;

    public GetItemDetailTool(MetadataSearchService searchService) {
        this(searchService, null, new ObjectMapper());
    }

    @Autowired
    public GetItemDetailTool(
            MetadataSearchService searchService,
            AssociationAnalyticsService analyticsService,
            ObjectMapper objectMapper) {
        this.searchService = searchService;
        this.analyticsService = analyticsService;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "get-item-detail";
    }

    @Override
    public String title() {
        return "条目详情";
    }

    @Override
    public String description() {
        return "按 UUID 查询注册条目详情，返回受管链完整视图（标识/版本/注册状态）与内容链字段（指称）；"
                + "对 DataElement/DataElementConcept/ValueDomain/ConceptualDomain 额外附带 associations 关联摘要。"
                + "接受受管项 UUID 或内容链 itemId UUID（browse/search 结果中的 id / itemId 字段均可）。"
                + "条目不存在时返回 [404] 错误。";
    }

    @Override
    public Map<String, Object> inputSchema() {
        return ToolSchemas.object(Map.of(
                "itemId", ToolSchemas.stringProp("条目 UUID（必填，受管项 id 或内容链 itemId）")),
                java.util.List.of("itemId"));
    }

    @Override
    public Object handle(Map<String, Object> arguments) {
        AdministeredItemResponse detail = searchService.findDetailByAnyId(requiredUuid(arguments, "itemId"));
        if (detail == null || analyticsService == null) {
            return detail;
        }
        ItemAssociationsSummary associations = analyticsService.getItemAssociations(detail.itemId(), detail.itemType());
        if (associations == null) {
            return detail;
        }
        Map<String, Object> combined = objectMapper.convertValue(detail, new TypeReference<LinkedHashMap<String, Object>>() {});
        combined.put("associations", associations);
        return combined;
    }
}
