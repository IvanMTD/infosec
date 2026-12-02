package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.OrgScope;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.OrgUnitRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrgUnitService {

    private final OrgUnitRepository repository;
    private final OrgTreeCache cache;

    public Flux<OrgUnit> findAll() {
        return repository.findAll();
    }

    public Mono<OrgUnit> get(long id) {
        return repository.findById(id);
    }

    public Mono<OrgUnit> getRoot() {
        return repository.findByParentIdIsNullOrderByNumberAscTitleAsc().next();
    }

    public Flux<OrgUnit> children(Long parentId) {
        Flux<OrgUnit> siblings = parentId == null
                ? repository.findByParentIdIsNullOrderByNumberAscTitleAsc()
                : repository.findByParentIdOrderByNumberAscTitleAsc(parentId);
        return siblings.filter(OrgUnit::isActive);
    }

    public Mono<OrgUnit> findByLegacyCode(String code) {
        return repository.findFirstByLegacyCode(code);
    }

    public Mono<OrgUnit> create(OrgUnit unit) {
        unit.setId(0);
        unit.setActive(true);
        unit.setCreatedAt(LocalDateTime.now());
        unit.setUpdatedAt(LocalDateTime.now());
        if (unit.getTitle() != null) {
            unit.setTitle(unit.getTitle().trim());
        }
        return parentOptional(unit.getParentId()).flatMap(parentOpt -> {
            OrgUnit parent = parentOpt.orElse(null);
            String basePath = parent == null ? "/" : parent.getPath();
            unit.setDepth(parent == null ? 0 : parent.getDepth() + 1);
            unit.setPath("");
            return nextNumber(unit.getParentId()).flatMap(number -> {
                if (unit.getNumber() == 0) {
                    unit.setNumber(number);
                }
                return repository.save(unit);
            }).flatMap(saved -> {
                saved.setPath(basePath + saved.getId() + "/");
                return repository.save(saved);
            }).flatMap(saved -> cache.refresh().thenReturn(saved));
        });
    }

    public Mono<OrgUnit> updateDetails(OrgUnit patch) {
        return repository.findById(patch.getId())
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Подразделение не найдено")))
                .flatMap(existing -> {
                    existing.setTitle(patch.getTitle() == null ? existing.getTitle() : patch.getTitle().trim());
                    existing.setDescription(patch.getDescription());
                    if (patch.getNumber() > 0) {
                        existing.setNumber(patch.getNumber());
                    }
                    existing.setSecurityUnit(patch.isSecurityUnit());
                    existing.setUpdatedAt(LocalDateTime.now());
                    return repository.save(existing).flatMap(saved -> cache.refresh().thenReturn(saved));
                });
    }

    public Mono<OrgUnit> move(long id, Long newParentId) {
        return repository.findAll().collectList().flatMap(all -> {
            Map<Long, OrgUnit> byId = new HashMap<>();
            for (OrgUnit unit : all) {
                byId.put(unit.getId(), unit);
            }
            OrgUnit node = byId.get(id);
            if (node == null) {
                return Mono.error(new IllegalArgumentException("Подразделение не найдено"));
            }
            OrgUnit newParent = newParentId == null ? null : byId.get(newParentId);
            if (newParentId != null && newParent == null) {
                return Mono.error(new IllegalArgumentException("Новый родитель не найден"));
            }
            if (newParent != null && (newParent.getId() == id || newParent.getPath().startsWith(node.getPath()))) {
                return Mono.error(new IllegalArgumentException("Нельзя переместить подразделение внутрь самого себя"));
            }
            String oldPath = node.getPath();
            String newPath = (newParent == null ? "/" : newParent.getPath()) + id + "/";
            List<OrgUnit> changed = new ArrayList<>();
            for (OrgUnit unit : all) {
                if (unit.getId() == id) {
                    unit.setParentId(newParentId);
                    unit.setPath(newPath);
                    unit.setDepth(newParent == null ? 0 : newParent.getDepth() + 1);
                    unit.setUpdatedAt(LocalDateTime.now());
                    changed.add(unit);
                } else if (unit.getPath().startsWith(oldPath)) {
                    String path = newPath + unit.getPath().substring(oldPath.length());
                    unit.setPath(path);
                    unit.setDepth((int) path.chars().filter(ch -> ch == '/').count() - 1);
                    unit.setUpdatedAt(LocalDateTime.now());
                    changed.add(unit);
                }
            }
            return Flux.fromIterable(changed)
                    .concatMap(repository::save)
                    .then(cache.refresh())
                    .then(Mono.just(node));
        });
    }

    public Mono<Void> delete(long id) {
        return repository.existsByParentId(id).flatMap(hasChildren -> {
            if (Boolean.TRUE.equals(hasChildren)) {
                return Mono.error(new IllegalArgumentException("Сначала удалите вложенные подразделения"));
            }
            return repository.deleteById(id).then(cache.refresh());
        });
    }

    /**
     * Находит или создаёт цепочку узлов по OU-цепочке из DN.
     * chain — от ближайшего OU к корню, как её возвращает DnParser.
     */
    public Mono<OrgUnit> resolveByLdap(List<String> chain, String ldapDn, String ldapGuid) {
        return resolveByLdapWithDns(chain, ldapDn == null || ldapDn.isBlank() ? List.of() : List.of(ldapDn), ldapGuid);
    }

    public Mono<OrgUnit> resolveByLdapWithDns(List<String> chain, List<String> dnChain, String ldapGuid) {
        List<String> titles = new ArrayList<>(chain);
        java.util.Collections.reverse(titles);
        List<String> dns = new ArrayList<>(dnChain);
        java.util.Collections.reverse(dns);
        return getRoot()
                .switchIfEmpty(Mono.defer(() -> {
                    OrgUnit root = new OrgUnit();
                    root.setTitle("ФЦПСР");
                    root.setDescription("Организация");
                    return create(root);
                }))
                .flatMap(root -> {
                    Mono<OrgUnit> current = Mono.just(root);
                    for (int i = 0; i < titles.size(); i++) {
                        final int index = i;
                        if (titles.get(index) == null || titles.get(index).isBlank()) {
                            continue;
                        }
                        current = current.flatMap(parent -> findOrCreateChild(parent, titles.get(index).trim())
                                .flatMap(unit -> {
                                    String dn = index < dns.size() ? dns.get(index) : null;
                                    if (dn != null && !dn.isBlank() && !dn.equalsIgnoreCase(unit.getLdapDn())) {
                                        unit.setLdapDn(dn);
                                        unit.setUpdatedAt(LocalDateTime.now());
                                        return repository.save(unit);
                                    }
                                    return Mono.just(unit);
                                }));
                    }
                    return current;
                })
                .flatMap(leaf -> {
                    if (ldapGuid != null && !ldapGuid.isBlank() && !ldapGuid.equals(leaf.getLdapGuid())) {
                        leaf.setLdapGuid(ldapGuid);
                        leaf.setUpdatedAt(LocalDateTime.now());
                        return repository.save(leaf);
                    }
                    return Mono.just(leaf);
                });
    }

    public Mono<OrgUnit> findOrCreateChild(OrgUnit parent, String title) {
        return repository.findFirstByParentIdAndTitleIgnoreCase(parent.getId(), title)
                .switchIfEmpty(Mono.defer(() -> {
                    OrgUnit unit = new OrgUnit();
                    unit.setParentId(parent.getId());
                    unit.setTitle(title);
                    unit.setDescription(title);
                    return create(unit);
                }));
    }

    public Mono<OrgScope> scopeFor(Implementer user) {
        return Mono.just(cache.scopeFor(user));
    }

    public OrgScope scopeNow(Implementer user) {
        return cache.scopeFor(user);
    }

    private Mono<Optional<OrgUnit>> parentOptional(Long parentId) {
        if (parentId == null) {
            return Mono.just(Optional.empty());
        }
        return repository.findById(parentId)
                .map(Optional::of)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Родительский узел не найден")));
    }

    private Mono<Integer> nextNumber(Long parentId) {
        Flux<OrgUnit> siblings = parentId == null
                ? repository.findByParentIdIsNullOrderByNumberAscTitleAsc()
                : repository.findByParentIdOrderByNumberAscTitleAsc(parentId);
        return siblings.map(OrgUnit::getNumber).reduce(0, Math::max).map(max -> max + 1);
    }

    public boolean isInSubtree(OrgUnit parent, OrgUnit child) {
        return parent != null && child != null
                && (Objects.equals(parent.getId(), child.getId()) || child.getPath().startsWith(parent.getPath()));
    }
}
