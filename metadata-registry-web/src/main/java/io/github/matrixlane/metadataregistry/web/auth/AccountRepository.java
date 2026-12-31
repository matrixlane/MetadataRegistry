package io.github.matrixlane.metadataregistry.web.auth;

import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.basicclasses.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import io.github.matrixlane.metadataregistry.commonfacilities.basicandcore.basicclasses.SystemRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {
    Optional<Account> findByUsername(String username);
    boolean existsByUsername(String username);
    List<Account> findTop2BySysRole(SystemRole sysRole);

    /** 旧库可能保留其他用户。只有缺少预置账户且候选唯一时才允许回退。 */
    default Optional<Account> personalOwner() {
        var primary = findByUsername("admin").filter(a -> a.getSysRole() == SystemRole.SUPER_ADMIN);
        if (primary.isPresent()) return primary;
        var candidates = findTop2BySysRole(SystemRole.SUPER_ADMIN);
        return candidates.size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();
    }
}
