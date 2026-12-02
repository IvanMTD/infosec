package net.security.infosec.repositories;

import net.security.infosec.models.entity.Implementer;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.security.core.userdetails.UserDetails;
import reactor.core.publisher.Mono;

public interface ImplementerRepository extends ReactiveCrudRepository<Implementer,Integer> {
    Mono<Implementer> findByEmail(String email);

    Mono<Implementer> findByEmailIgnoreCase(String email);

    reactor.core.publisher.Flux<Implementer> findByOrgUnitId(Long orgUnitId);
}
