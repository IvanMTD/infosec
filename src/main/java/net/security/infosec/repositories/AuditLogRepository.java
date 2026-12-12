package net.security.infosec.repositories;

import net.security.infosec.models.entity.AuditLog;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

public interface AuditLogRepository extends ReactiveCrudRepository<AuditLog, Long> {
    Mono<Long> deleteByEventTimeBefore(LocalDateTime cutoff);
}
