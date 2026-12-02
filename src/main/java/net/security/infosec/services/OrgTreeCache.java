package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.OrgScope;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.OrgUnitRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Дерево подразделений в памяти. Организация небольшая, поэтому кэш целиком
 * быстрее и проще, чем рекурсивные запросы на каждую проверку прав.
 * Обновляется при старте и после любых изменений дерева.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrgTreeCache implements ApplicationListener<ApplicationReadyEvent> {

    private final OrgUnitRepository repository;
    private volatile Map<Long, OrgUnit> units = Map.of();

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        refresh().subscribe(
                ignored -> log.info("Дерево подразделений загружено: {} узлов", units.size()),
                error -> log.error("Не удалось загрузить дерево подразделений", error)
        );
    }

    public Mono<Void> refresh() {
        return repository.findAll()
                .collectMap(OrgUnit::getId)
                .doOnNext(map -> units = map)
                .then();
    }

    public Map<Long, OrgUnit> all() {
        return units;
    }

    public OrgUnit get(Long id) {
        return id == null ? null : units.get(id);
    }

    public String title(Long id) {
        OrgUnit unit = get(id);
        return unit == null ? null : unit.getTitle();
    }

    public boolean isSecurityUnit(Long id) {
        OrgUnit unit = get(id);
        return unit != null && unit.isSecurityUnit();
    }

    public OrgScope scopeFor(Implementer user) {
        if (user == null) {
            return OrgScope.empty();
        }
        OrgUnit own = get(user.getOrgUnitId());
        Role role = user.getRole() == null ? Role.WORKER : user.getRole();

        if (role == Role.ADMIN) {
            return new OrgScope(true, true, true, Set.of(), Set.of(), Set.of(), own);
        }
        if (role == Role.DIRECTOR) {
            return new OrgScope(true, true, false, Set.of(), Set.of(), Set.of(), own);
        }
        if (role == Role.GUIDE_ADMIN) {
            return new OrgScope(false, false, false, Set.of(), Set.of(), Set.of(), own);
        }
        if (own == null) {
            if (role == Role.MANAGER_ADN_KEP) {
                return new OrgScope(false, false, true, Set.of(), Set.of(), Set.of(), null);
            }
            return new OrgScope(false, false, false, Set.of(), Set.of(), Set.of(), null);
        }

        Set<Long> ancestors = new HashSet<>();
        Set<Long> descendants = new HashSet<>();
        for (OrgUnit unit : units.values()) {
            if (own.getPath().startsWith(unit.getPath())) {
                ancestors.add(unit.getId());
            }
            if (unit.getPath().startsWith(own.getPath())) {
                descendants.add(unit.getId());
            }
        }

        boolean manager = role.isManager();
        Set<Long> content = new HashSet<>(ancestors);
        Set<Long> people = new HashSet<>();
        Set<Long> ecp = new HashSet<>();
        if (manager) {
            content.addAll(descendants);
            people.addAll(descendants);
            // Новый роль-флаг ЭЦП: видит и обслуживает все сертификаты.
            if (role == Role.MANAGER_ADN_KEP) {
                return new OrgScope(false, false, true, content, people, Set.of(), own);
            }
        } else {
            people.add(own.getId());
        }
        return new OrgScope(false, false, false, content, people, ecp, own);
    }

    public boolean canViewContent(Implementer user, Long unitId) {
        return scopeFor(user).canViewContent(unitId);
    }

    public boolean canViewPeople(Implementer user, Long unitId) {
        return scopeFor(user).canViewPeople(unitId);
    }

    public boolean canViewEcp(Implementer user, Long unitId) {
        return scopeFor(user).canViewEcp(unitId);
    }

    /**
     * Для фильтров: id разрешённых узлов. null означает «все».
     */
    public Set<Long> contentUnitIds(Implementer user) {
        OrgScope scope = scopeFor(user);
        if (scope.allContent()) {
            return null;
        }
        return new HashSet<>(scope.contentUnits());
    }

    public Set<Long> peopleUnitIds(Implementer user) {
        OrgScope scope = scopeFor(user);
        if (scope.allPeople()) {
            return null;
        }
        return new HashSet<>(scope.peopleUnits());
    }

    public Map<Long, String> titles() {
        Map<Long, String> result = new HashMap<>();
        units.forEach((id, unit) -> result.put(id, unit.getTitle()));
        return result;
    }
}
