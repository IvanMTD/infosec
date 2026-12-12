package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.AuditPage;
import net.security.infosec.models.entity.AuditLog;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.repositories.AuditLogRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.r2dbc.core.R2dbcEntityTemplate;
import org.springframework.data.relational.core.query.Criteria;
import org.springframework.data.relational.core.query.Query;
import org.springframework.http.HttpStatusCode;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository repository;
    private final R2dbcEntityTemplate template;
    private final AppSettingsService appSettingsService;

    public Mono<Void> logLogin(Implementer user, boolean success, String error) {
        AuditLog entry = base(user, "AUTH", "AUTH", "LOGIN", "/login");
        entry.setHttpMethod("POST");
        entry.setDetails("authSource=" + (user.getAuthSource() == null ? "LOCAL" : user.getAuthSource()));
        entry.setSuccess(success);
        entry.setError(truncate(error, 1000));
        return save(entry);
    }

    public Mono<Void> logLoginAttempt(String email, boolean success, String error) {
        AuditLog entry = new AuditLog();
        entry.setEventTime(LocalDateTime.now());
        entry.setEventType("AUTH");
        entry.setCategory("AUTH");
        entry.setActorEmail(email);
        entry.setAction("LOGIN");
        entry.setHttpMethod("POST");
        entry.setPath("/login");
        entry.setSuccess(success);
        entry.setError(truncate(error, 1000));
        return save(entry);
    }

    public Mono<Void> logAction(Implementer user, String method, String path, String query,
                                HttpStatusCode status, long durationMs, String error,
                                String ip, String userAgent) {
        AuditLog entry = base(user, "ACTION", category(path), method + " " + path, path);
        entry.setHttpMethod(method);
        entry.setDetails(truncate("query=" + sanitize(query)
                + "; durationMs=" + durationMs
                + "; status=" + (status == null ? "" : status.value()), 2000));
        entry.setSuccess(error == null && (status == null || !status.isError()));
        entry.setError(truncate(error, 1000));
        entry.setIp(truncate(ip, 64));
        entry.setUserAgent(truncate(userAgent, 512));
        return save(entry);
    }

    public Mono<AuditPage> search(LocalDate from, LocalDate to, String type, String q,
                                  Boolean success, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        int safePage = Math.max(page, 0);

        Criteria criteria = Criteria.where("event_time").isNotNull();
        if (from != null) {
            criteria = criteria.and("event_time").greaterThanOrEquals(from.atStartOfDay());
        }
        if (to != null) {
            criteria = criteria.and("event_time").lessThan(to.plusDays(1).atStartOfDay());
        }
        if (type != null && !type.isBlank()) {
            criteria = criteria.and("event_type").is(type);
        }
        if (success != null) {
            criteria = criteria.and("success").is(success);
        }
        if (q != null && !q.isBlank()) {
            String like = "%" + q.trim() + "%";
            Criteria text = Criteria.where("actor_email").like(like)
                    .or("actor_name").like(like)
                    .or("action").like(like)
                    .or("path").like(like)
                    .or("details").like(like)
                    .or("error").like(like);
            criteria = criteria.and(text);
        }

        Query query = Query.query(criteria)
                .sort(Sort.by(Sort.Direction.DESC, "event_time"))
                .limit(safeSize)
                .offset((long) safePage * safeSize);

        Mono<Long> total = template.count(Query.query(criteria), AuditLog.class);
        Mono<List<AuditLog>> logs = template.select(AuditLog.class)
                .matching(query)
                .all()
                .collectList();

        return Mono.zip(total, logs)
                .map(tuple -> new AuditPage(tuple.getT2(), tuple.getT1(), safePage, safeSize));
    }

    public Mono<Integer> retentionDays() {
        return appSettingsService.getAuditRetentionDays();
    }

    public Mono<Long> cleanup() {
        return retentionDays()
                .flatMap(days -> repository.deleteByEventTimeBefore(LocalDateTime.now().minusDays(days)))
                .doOnNext(count -> log.info("Аудит: удалено {} записей старше срока хранения", count));
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void scheduledCleanup() {
        cleanup().subscribe(
                ignored -> { },
                error -> log.warn("Не удалось очистить аудит: {}", error.getMessage())
        );
    }

    private AuditLog base(Implementer user, String eventType, String category, String action, String path) {
        AuditLog entry = new AuditLog();
        entry.setEventTime(LocalDateTime.now());
        entry.setEventType(eventType);
        entry.setCategory(category);
        entry.setAction(truncate(action, 512));
        entry.setPath(truncate(path, 512));
        if (user != null) {
            entry.setActorId(user.getId());
            entry.setActorEmail(user.getEmail());
            entry.setActorName(truncate(user.getFullName(), 256));
            entry.setActorRole(user.getRole() == null ? null : user.getRole().name());
            entry.setAuthSource(user.getAuthSource());
        }
        return entry;
    }

    private Mono<Void> save(AuditLog entry) {
        return repository.save(entry)
                .doOnError(error -> log.warn("Не удалось записать аудит: {}", error.getMessage()))
                .onErrorResume(error -> Mono.empty())
                .then();
    }

    private String category(String path) {
        if (path == null) return "SYSTEM";
        if (path.startsWith("/task")) return "TASK";
        if (path.startsWith("/documents")) return "DOCUMENTS";
        if (path.startsWith("/vault")) return "ECP";
        if (path.startsWith("/admin/users")) return "USERS";
        if (path.startsWith("/admin/settings")) return "SETTINGS";
        if (path.startsWith("/admin/systems")) return "SYSTEMS";
        if (path.startsWith("/guide") || path.startsWith("/admin/employees")) return "GUIDE";
        return "SYSTEM";
    }

    private String sanitize(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        return query.replaceAll("(?i)(password|passwd|pass|token|secret)=([^&]*)", "$1=***");
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
