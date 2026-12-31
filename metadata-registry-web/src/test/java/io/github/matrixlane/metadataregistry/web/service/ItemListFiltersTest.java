package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ItemListFiltersTest {

    @Test
    void parseRegistrationStatuses_blankOrEmpty_returnsEmptyList() {
        assertThat(ItemListFilters.parseRegistrationStatuses(null)).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses("")).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses("   ")).isEmpty();
        assertThat(ItemListFilters.parseRegistrationStatuses(" , , ")).isEmpty();
    }

    @Test
    void parseRegistrationStatuses_singleValue_returnsSingleton() {
        assertThat(ItemListFilters.parseRegistrationStatuses("INCOMPLETE"))
                .containsExactly(RegistrationStatus.INCOMPLETE);
    }

    @Test
    void parseRegistrationStatuses_multiValue_trimsUppercasesDeduplicatesAndKeepsOrder() {
        assertThat(ItemListFilters.parseRegistrationStatuses(" incomplete , recorded ,INCOMPLETE,, "))
                .containsExactly(RegistrationStatus.INCOMPLETE, RegistrationStatus.RECORDED);
    }

    @Test
    void parseRegistrationStatuses_invalidToken_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ItemListFilters.parseRegistrationStatuses("NOT_A_STATUS"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("NOT_A_STATUS");
        assertThatThrownBy(() -> ItemListFilters.parseRegistrationStatuses("INCOMPLETE,BOGUS"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BOGUS");
    }

    @Test
    void byRegistrationStatuses_nullOrEmpty_returnsNullSpecification() {
        assertThat(ItemListFilters.byRegistrationStatuses(null)).isNull();
        assertThat(ItemListFilters.byRegistrationStatuses(List.of())).isNull();
    }

    @Test
    void parseDataTypeIds_blankOrEmpty_returnsEmptyList() {
        assertThat(ItemListFilters.parseDataTypeIds(null)).isEmpty();
        assertThat(ItemListFilters.parseDataTypeIds("")).isEmpty();
        assertThat(ItemListFilters.parseDataTypeIds(" , , ")).isEmpty();
    }

    @Test
    void parseDataTypeIds_singleAndMultiUuid_trimsDeduplicatesAndKeepsOrder() {
        java.util.UUID a = java.util.UUID.fromString("f526e751-d0f1-42a2-8299-0228c120e820");
        java.util.UUID b = java.util.UUID.fromString("2ac96c02-7a11-4647-ad66-c56c0ec43581");
        assertThat(ItemListFilters.parseDataTypeIds(a.toString())).containsExactly(a);
        assertThat(ItemListFilters.parseDataTypeIds(" " + a + " , " + b.toString().toUpperCase() + "," + a + ", "))
                .containsExactly(a, b);
    }

    @Test
    void parseDataTypeIds_invalidUuidOrShortForm_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> ItemListFilters.parseDataTypeIds("not-a-uuid"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not-a-uuid");
        assertThatThrownBy(() -> ItemListFilters.parseDataTypeIds("1-1-1-1-1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
