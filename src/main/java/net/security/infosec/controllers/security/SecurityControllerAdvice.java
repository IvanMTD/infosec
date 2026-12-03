package net.security.infosec.controllers.security;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.TaskRepository;
import net.security.infosec.services.OrgTreeCache;
import net.security.infosec.services.AccountMergeAuditService;
import net.security.infosec.services.VaultService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.reactive.result.view.CsrfRequestDataValueProcessor;
import org.springframework.security.web.server.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

@ControllerAdvice
@RequiredArgsConstructor
public class SecurityControllerAdvice {
    private final TaskRepository taskRepository;
    private final VaultService vaultService;
    private final OrgTreeCache orgTreeCache;
    private final AccountMergeAuditService accountMergeAuditService;

    @ModelAttribute
    Mono<CsrfToken> csrfToken(ServerWebExchange exchange) {
        Mono<CsrfToken> csrfToken = exchange.getAttribute(CsrfToken.class.getName());
        return csrfToken.doOnSuccess(token -> exchange.getAttributes().put(CsrfRequestDataValueProcessor.DEFAULT_CSRF_ATTR_NAME, token));
    }

    @ModelAttribute(name = "userName")
    public Mono<String> userName(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            return Mono.just(implementer.getFullName());
        }else{
            return Mono.empty();
        }
    }

    @ModelAttribute(name = "auth")
    public Boolean isAuthenticate(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            return true;
        }else{
            return false;
        }
    }

    @ModelAttribute(name = "admin")
    public Mono<Boolean> isAdmin(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            if(implementer.getRole().equals(Role.ADMIN)){
                return Mono.just(true);
            }else{
                return Mono.just(false);
            }
        }else{
            return Mono.just(false);
        }
    }

    @ModelAttribute(name = "director")
    public Mono<Boolean> isDirector(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            if(implementer.getRole().equals(Role.DIRECTOR)){
                return Mono.just(true);
            }else{
                return Mono.just(false);
            }
        }else{
            return Mono.just(false);
        }
    }

    @ModelAttribute(name = "manager")
    public Mono<Boolean> isManager(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            return Mono.just(implementer.getRole().isManager());
        }
        return Mono.just(false);
    }

    @ModelAttribute(name = "kepAdmin")
    public Mono<Boolean> isKepAdmin(@AuthenticationPrincipal Implementer implementer){
        return Mono.just(implementer != null && implementer.getRole() == Role.MANAGER_ADN_KEP);
    }

    @ModelAttribute(name = "worker")
    public Mono<Boolean> isWorker(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            if(implementer.getRole().equals(Role.WORKER)){
                return Mono.just(true);
            }else{
                return Mono.just(false);
            }
        }else{
            return Mono.just(false);
        }
    }

    @ModelAttribute(name = "gAdmin")
    public Mono<Boolean> isGuideAdmin(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null){
            if(implementer.getRole().equals(Role.GUIDE_ADMIN)){
                return Mono.just(true);
            }else{
                return Mono.just(false);
            }
        }else{
            return Mono.just(false);
        }
    }

    @ModelAttribute(name = "current_year")
    public Mono<Integer> year(){
        return Mono.just(LocalDate.now().getYear());
    }

    @ModelAttribute(name = "serviceTitle")
    public Mono<String> serviceTitle(@AuthenticationPrincipal Implementer implementer){
        String systemName = "Система безопасности и поддержки (СиБП)";
        if(implementer == null){
            return Mono.just(systemName);
        }
        if(!"LDAP".equalsIgnoreCase(implementer.getAuthSource())){
            return Mono.just(systemName);
        }
        String title = orgTreeCache.title(implementer.getOrgUnitId());
        if(title == null || title.isBlank() || "ФЦПСР".equalsIgnoreCase(title)){
            return Mono.just(systemName);
        }
        return Mono.just(title);
    }

    @ModelAttribute(name = "currentUnitTitle")
    public Mono<String> currentUnitTitle(@AuthenticationPrincipal Implementer implementer){
        if(implementer == null || implementer.getOrgUnitId() == null){
            return Mono.just("—");
        }
        String title = orgTreeCache.title(implementer.getOrgUnitId());
        return Mono.just(title == null || title.isBlank() ? "—" : title);
    }

    @ModelAttribute(name = "workDayEnd")
    public Mono<String> workDayEnd(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null && implementer.getWorkDayEnd() != null){
            return Mono.just(implementer.getWorkDayEnd().toString());
        }else{
            return Mono.just("18:00");
        }
    }

    @ModelAttribute(name = "isIB")
    public Mono<Boolean> isIB(@AuthenticationPrincipal Implementer implementer){
        if(implementer != null && orgTreeCache.isSecurityUnit(implementer.getOrgUnitId())){
            return Mono.just(true);
        }
        return Mono.just(false);
    }

    @ModelAttribute(name = "unacceptedTasks")
    public Mono<Integer> unacceptedTasks(@AuthenticationPrincipal Implementer implementer){
        if(implementer == null){
            return Mono.just(0);
        }
        return taskRepository.findAllByImplementerId(implementer.getId())
                .filter(task -> "ASSIGNED".equals(task.getTaskType())
                        && !task.isAccepted()
                        && !task.isClosed()
                        && !task.isClosedByInitiator())
                .count()
                .map(Long::intValue);
    }

    @ModelAttribute(name = "ldapMergeCount")
    public Mono<Integer> ldapMergeCount(@AuthenticationPrincipal Implementer implementer){
        if (implementer == null || implementer.getRole() != Role.ADMIN) {
            return Mono.just(0);
        }
        return accountMergeAuditService.countUnresolved().map(Long::intValue);
    }

    @ModelAttribute(name = "expiringEcpCount")
    public Mono<Integer> expiringEcpCount(@AuthenticationPrincipal Implementer implementer){
        if (implementer == null) {
            return Mono.just(0);
        }
        return vaultService.countExpiring(implementer).map(Long::intValue);
    }

    @ModelAttribute(name = "dueSoonTaskCount")
    public Mono<Integer> dueSoonTaskCount(@AuthenticationPrincipal Implementer implementer){
        if(implementer == null){
            return Mono.just(0);
        }
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);
        return taskRepository.findAllByImplementerId(implementer.getId())
                .filter(task -> "ASSIGNED".equals(task.getTaskType())
                        && !task.isClosed()
                        && !task.isClosedByInitiator()
                        && task.getDeadline() != null
                        && !task.getDeadline().isBefore(today)
                        && !task.getDeadline().isAfter(tomorrow))
                .count()
                .map(Long::intValue);
    }

    @ModelAttribute(name = "overdueTaskCount")
    public Mono<Integer> overdueTaskCount(@AuthenticationPrincipal Implementer implementer){
        if(implementer == null){
            return Mono.just(0);
        }
        LocalDate today = LocalDate.now();
        return taskRepository.findAllByImplementerId(implementer.getId())
                .filter(task -> "ASSIGNED".equals(task.getTaskType())
                        && !task.isClosed()
                        && !task.isClosedByInitiator()
                        && task.getDeadline() != null
                        && task.getDeadline().isBefore(today))
                .count()
                .map(Long::intValue);
    }
}
