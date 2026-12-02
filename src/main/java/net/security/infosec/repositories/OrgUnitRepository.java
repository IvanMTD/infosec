package net.security.infosec.repositories;

import net.security.infosec.models.entity.OrgUnit;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface OrgUnitRepository extends ReactiveCrudRepository<OrgUnit, Long> {
    Flux<OrgUnit> findByParentIdOrderByNumberAscTitleAsc(Long parentId);

    Flux<OrgUnit> findByParentIdIsNullOrderByNumberAscTitleAsc();

    Mono<OrgUnit> findFirstByParentIdAndTitleIgnoreCase(Long parentId, String title);

    Mono<OrgUnit> findFirstByTitleIgnoreCase(String title);

    Mono<OrgUnit> findFirstByLdapGuid(String ldapGuid);

    Mono<OrgUnit> findFirstByLdapDnIgnoreCase(String ldapDn);

    Mono<OrgUnit> findFirstByLegacyCode(String legacyCode);

    Flux<OrgUnit> findByActiveTrue();

    Mono<Boolean> existsByParentId(Long parentId);

    Flux<OrgUnit> findByPathStartingWith(String pathPrefix);
}
