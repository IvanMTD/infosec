package net.security.infosec.component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import net.security.infosec.services.AuditService;
import net.security.infosec.services.DynamicLdapTemplate;
import net.security.infosec.services.ImplementerService;
import net.security.infosec.services.LdapAuthenticationService;
import net.security.infosec.services.LdapUnavailableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Маршрутизация входа:
 * - ADMIN всегда входит по локальному паролю;
 * - при включённом AD остальные пользователи входят только через AD;
 * - при выключенном/недоступном AD работает локальный пароль.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AppAuthenticationManager implements ReactiveAuthenticationManager {

    private final ImplementerService implementerService;
    private final PasswordEncoder passwordEncoder;
    private final LdapAuthenticationService ldapAuthenticationService;
    private final DynamicLdapTemplate dynamicLdap;
    private final AuditService auditService;

    @Override
    public Mono<Authentication> authenticate(Authentication authentication) {
        String login = authentication.getPrincipal() == null ? "" : authentication.getPrincipal().toString();
        String password = authentication.getCredentials() == null ? "" : authentication.getCredentials().toString();

        return Mono.fromCallable(dynamicLdap::isEnabled)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(ldapEnabled -> implementerService.findByEmail(login)
                        .flatMap(local -> route(local, login, password, ldapEnabled))
                        .switchIfEmpty(Mono.defer(() -> {
                            if (ldapEnabled) {
                                return ldapAuthenticationService.authenticate(login, password);
                            }
                            return Mono.error(new BadCredentialsException("Неверный логин или пароль"));
                        })))
                .flatMap(implementer -> auditService.logLogin(implementer, true, null)
                        .thenReturn(new UsernamePasswordAuthenticationToken(
                                implementer, null, implementer.getAuthorities())))
                .cast(Authentication.class)
                .onErrorResume(error -> auditService.logLoginAttempt(login, false, error.getMessage())
                        .then(Mono.error(error)));
    }

    private Mono<Implementer> route(Implementer local, String login, String password, boolean ldapEnabled) {
        if (local.getRole() == Role.ADMIN) {
            return localPassword(local, password);
        }
        if (!ldapEnabled) {
            return localPassword(local, password);
        }
        return ldapAuthenticationService.authenticate(login, password)
                .onErrorResume(LdapUnavailableException.class, error -> {
                    log.warn("AD недоступен, локальный вход запрещён для {}: {}", login, error.getMessage());
                    return Mono.error(new BadCredentialsException(
                            "Active Directory недоступен. Локальный вход разрешён только администратору."));
                });
    }

    private Mono<Implementer> localPassword(Implementer local, String password) {
        if (!local.isEnabled()) {
            return Mono.error(new DisabledException("Пользователь заблокирован"));
        }
        if (local.getPassword() == null || !passwordEncoder.matches(password, local.getPassword())) {
            return Mono.error(new BadCredentialsException("Неверный логин или пароль"));
        }
        return Mono.just(local);
    }
}
