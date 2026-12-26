package io.github.matrixlane.metadataregistry.web.controller;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import io.github.matrixlane.metadataregistry.web.common.ApiResponse;
import io.github.matrixlane.metadataregistry.web.common.BusinessException;
import io.github.matrixlane.metadataregistry.web.common.PageResponse;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationCoverageSummary;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationLinkRow;
import io.github.matrixlane.metadataregistry.web.dto.association.AssociationQueryMode;
import io.github.matrixlane.metadataregistry.web.dto.association.StandardAssociationType;
import io.github.matrixlane.metadataregistry.web.service.AssociationAnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AssociationAnalyticsController} 单元测试。
 */
class AssociationAnalyticsControllerTest {

    private final AssociationAnalyticsService service = mock(AssociationAnalyticsService.class);
    private final AssociationAnalyticsController controller = new AssociationAnalyticsController(service);

    @Test
    void coverage_shouldDelegateParamsAndReturnApiResponse() {
        AssociationCoverageSummary summary = new AssociationCoverageSummary(
                "data-element-meaning", "DataElement", "DataElementConcept",
                10, 10, 0, 1.0, true, List.of());
        when(service.getCoverage(eq(StandardAssociationType.DATA_ELEMENT_MEANING),
                eq(RegistrationStatus.RECORDED), isNull(), isNull(), isNull(), eq(true)))
                .thenReturn(List.of(summary));

        ApiResponse<List<AssociationCoverageSummary>> resp = controller.coverage(
                "data-element-meaning", RegistrationStatus.RECORDED, null, null, null, "registrationStatus");

        assertThat(resp.getCode()).isEqualTo(0);
        assertThat(resp.getData()).containsExactly(summary);
    }

    @Test
    void coverage_shouldRejectUnknownGroupBy() {
        assertThatThrownBy(() -> controller.coverage(null, null, null, null, null, "unknown"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void query_shouldCapPageSizeAt100() {
        when(service.queryLinks(eq(StandardAssociationType.DATA_ELEMENT_DOMAIN),
                eq(AssociationQueryMode.UNLINKED), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of()));

        ApiResponse<PageResponse<AssociationLinkRow>> resp = controller.query(
                "data-element-domain", "UNLINKED", null, null, null, null,
                null, null, null, null, -1, 500);

        assertThat(resp.getCode()).isEqualTo(0);
        verify(service).queryLinks(eq(StandardAssociationType.DATA_ELEMENT_DOMAIN),
                eq(AssociationQueryMode.UNLINKED), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), eq(PageRequest.of(0, 100)));
    }
}
