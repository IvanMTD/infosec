package net.security.infosec.component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.services.AuditService;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.Set;

@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@RequiredArgsConstructor
public class AuditWebFilter implements WebFilter {

    private static final Set<String> MUTATING = Set.of("POST", "PUT", "DELETE", "PATCH");
    private static final Set<String> SKIP = Set.of(
            "/login", "/css/", "/js/", "/img/", "/favicon", "/actuator"
    );

    private final AuditService auditService;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String method = exchange.getRequest().getMethod() == null
                ? "GET"
                : exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getPath().value();
        if (!MUTATING.contains(method) || SKIP.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        long started = System.currentTimeMillis();
        String query = exchange.getRequest().getURI().getQuery();
        String ip = clientIp(exchange);
        String userAgent = exchange.getRequest().getHeaders().getFirst("User-Agent");

        Mono<Implementer> actor = ReactiveSecurityContextHolder.getContext()
                .map(context -> context.getAuthentication())
                .filter(Authentication::isAuthenticated)
                .map(Authentication::getPrincipal)
                .cast(Implementer.class)
                .onErrorResume(error -> Mono.empty())
                .cache();

        return actor.hasElement()
                .flatMap(hasUser -> execute(exchange, chain, actor, method, path, query, started, ip, userAgent));
    }

    private Mono<Void> execute(ServerWebExchange exchange, WebFilterChain chain, Mono<Implementer> actor,
                               String method, String path, String query, long started,
                               String ip, String userAgent) {
        return chain.filter(exchange)
                .then(Mono.defer(() -> write(actor, exchange, method, path, query, started, null, ip, userAgent)))
                .onErrorResume(error -> write(actor, exchange, method, path, query, started,
                        error.getMessage(), ip, userAgent).then(Mono.error(error)));
    }

    private Mono<Void> write(Mono<Implementer> actor, ServerWebExchange exchange,
                             String method, String path, String query, long started,
                             String error, String ip, String userAgent) {
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        long duration = System.currentTimeMillis() - started;
        return actor
                .flatMap(user -> auditService.logAction(user, method, path, query, status, duration, error, ip, userAgent)
                        .thenReturn(true))
                .switchIfEmpty(Mono.defer(() -> auditService.logAction(null, method, path, query, status, duration, error, ip, userAgent)
                        .thenReturn(true)))
                .then();
    }

    private String clientIp(ServerWebExchange exchange) {
        String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        var remote = exchange.getRequest().getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return null;
        }
        return remote.getAddress().getHostAddress();
    }
}
