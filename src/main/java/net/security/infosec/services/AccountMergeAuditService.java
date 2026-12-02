package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.AccountMergeAudit;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.LdapUser;
import net.security.infosec.repositories.AccountMergeAuditRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountMergeAuditService {

    private final AccountMergeAuditRepository repository;

    public Mono<AccountMergeAudit> logMerge(Implementer implementer, LdapUser ldapUser, String note) {
        AccountMergeAudit audit = new AccountMergeAudit();
        audit.setImplementerId(implementer.getId());
        audit.setEmail(implementer.getEmail());
        audit.setLdapDn(ldapUser.dn());
        audit.setLdapLogin(ldapUser.login());
        audit.setMergedAt(LocalDateTime.now());
        audit.setResolved(false);
        audit.setNote(note);
        return repository.save(audit)
                .doOnNext(saved -> log.info("Автопривязка LDAP: {} -> {} ({})",
                        ldapUser.email(), implementer.getEmail(), note));
    }

    public Flux<AccountMergeAudit> unresolved() {
        return repository.findByResolvedFalseOrderByMergedAtDesc();
    }

    public Flux<AccountMergeAudit> history() {
        return repository.findByResolvedTrueOrderByMergedAtDesc();
    }

    public Mono<Long> countUnresolved() {
        return repository.countByResolvedFalse();
    }

    public Mono<Void> resolve(long id) {
        return repository.findById(id)
                .flatMap(audit -> {
                    audit.setResolved(true);
                    audit.setResolvedAt(LocalDateTime.now());
                    return repository.save(audit);
                })
                .then();
    }
}
