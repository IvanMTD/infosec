package net.security.infosec.repositories;

import net.security.infosec.models.entity.AccountMergeAudit;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccountMergeAuditRepository extends ReactiveCrudRepository<AccountMergeAudit, Long> {
    Flux<AccountMergeAudit> findByResolvedFalseOrderByMergedAtDesc();

    Flux<AccountMergeAudit> findByResolvedTrueOrderByMergedAtDesc();

    Mono<Long> countByResolvedFalse();
}
