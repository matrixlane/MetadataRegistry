package io.github.matrixlane.metadataregistry.web.service;

import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.core.Item;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.AdministeredItem;
import io.github.matrixlane.metadataregistry.commonfacilities.registration.RegistrationStatus;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class ItemListFilters {

    private ItemListFilters() {
    }

    public static List<RegistrationStatus> parseRegistrationStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<RegistrationStatus> statuses = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String token = part.trim().toUpperCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            try {
                statuses.add(RegistrationStatus.valueOf(token));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("无效的注册状态: " + part.trim(), ex);
            }
        }
        return List.copyOf(statuses);
    }

    public static List<UUID> parseDataTypeIds(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<UUID> ids = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            if (token.length() != 36) {
                throw new IllegalArgumentException("无效的数据类型 ID: " + token);
            }
            try {
                ids.add(UUID.fromString(token));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("无效的数据类型 ID: " + token, ex);
            }
        }
        return List.copyOf(ids);
    }

    public static <T extends Item> Specification<T> byRegistrationStatuses(Collection<RegistrationStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return null;
        }
        List<RegistrationStatus> values = List.copyOf(statuses);
        return (root, query, cb) -> {
            Subquery<UUID> subquery = query.subquery(UUID.class);
            Root<AdministeredItem> ai = subquery.from(AdministeredItem.class);
            subquery.select(ai.get("item").get("id")).where(cb.and(
                    cb.equal(ai.get("item").get("id"), root.get("id")),
                    ai.get("registrationState").get("registrationStatus").in(values)
            ));
            return cb.exists(subquery);
        };
    }
}
