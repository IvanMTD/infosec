package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.Employee;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.repositories.EmployeeRepository;
import net.security.infosec.repositories.OrgUnitRepository;
import net.security.infosec.utils.DnParser;
import org.springframework.ldap.core.ContextMapper;
import org.springframework.ldap.core.DirContextOperations;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.stereotype.Service;

import javax.naming.directory.SearchControls;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Синхронизация справочника из AD по DN реальных пользователей.
 * Структура строится только из OU, в которых есть сотрудники,
 * а не из всех OU домена (иначе в дерево попадают Workstation, DrWeb и т.п.).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LdapSyncService {

    private final DynamicLdapTemplate dynamicLdap;
    private final AppSettingsService appSettingsService;
    private final EmployeeRepository employeeRepository;
    private final OrgUnitRepository orgUnitRepository;
    private final OrgUnitService orgUnitService;
    private final OrgTreeCache orgTreeCache;

    public void scheduledSync() {
        Boolean enabled = appSettingsService.isLdapSyncEnabled().block();
        if (enabled == null || !enabled) {
            log.debug("LDAP синхронизация отключена — пропускаем");
            return;
        }
        log.info("Запуск плановой синхронизации с AD...");
        try {
            log.info("Плановая синхронизация завершена: {}", syncAll());
        } catch (Exception e) {
            log.error("Ошибка плановой синхронизации", e);
        }
    }

    public Map<String, Object> syncAll() {
        LdapTemplate ldap = getLdap();
        String ignoreOu = ignoreOu();
        List<AdUser> users = loadUsers(ldap, ignoreOu);

        Map<String, Object> result = new LinkedHashMap<>();
        Set<Long> seenUnits = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();
        int employees = 0;
        int nextNumber = employeeRepository.findAll().map(Employee::getNumber).reduce(0, Math::max).block() + 1;

        for (AdUser user : users) {
            if (user.email() == null || user.email().isBlank()) {
                continue;
            }
            seenEmails.add(user.email().toLowerCase());
            List<String> chain = user.orgChain().isEmpty() ? List.of("Администрация") : user.orgChain();
            OrgUnit unit = orgUnitService.resolveByLdapWithDns(chain, user.orgDns(), null).block();
            if (unit == null) {
                continue;
            }
            addPathIds(unit.getPath(), seenUnits);

            Optional<Employee> existing = employeeRepository
                    .findByEmailIgnoreCase(user.email()).next().blockOptional();
            Employee employee = existing.orElseGet(Employee::new);
            if (existing.isEmpty()) {
                employee.setNumber(nextNumber++);
            }
            employee.setEmail(user.email());
            employee.setLastname(user.lastName());
            employee.setName(user.firstName());
            employee.setMiddleName(user.middleName());
            employee.setPosition(user.position());
            employee.setPhone(user.phone());
            employee.setPersonalPhone(user.personalPhone());
            employee.setOrgUnitId(unit.getId());
            employee.setDepartmentId(0);
            employee.setDivisionId(0);
            employeeRepository.save(employee).block();
            employees++;
        }

        int detached = detachMissing(seenEmails);
        int deactivated = deactivateMissingUnits(seenUnits);
        orgTreeCache.refresh().block();

        result.put("users", users.size());
        result.put("units", seenUnits.size());
        result.put("employees", employees);
        result.put("detached", detached);
        result.put("deactivatedUnits", deactivated);
        return result;
    }

    public List<Map<String, Object>> preview(String search) {
        LdapTemplate ldap = getLdap();
        String ignoreOu = ignoreOu();
        List<AdUser> users = loadUsers(ldap, ignoreOu);
        String needle = search == null ? "" : search.trim().toLowerCase();
        List<Map<String, Object>> result = new ArrayList<>();
        for (AdUser user : users) {
            if (!needle.isBlank()
                    && (user.fullName() == null || !user.fullName().toLowerCase().contains(needle))
                    && (user.email() == null || !user.email().toLowerCase().contains(needle))) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("ad", user);
            Map<String, Object> db = new LinkedHashMap<>();
            if (user.email() != null) {
                Optional<Employee> existing = employeeRepository
                        .findByEmailIgnoreCase(user.email()).next().blockOptional();
                if (existing.isPresent()) {
                    Employee employee = existing.get();
                    db.put("id", employee.getId());
                    db.put("lastname", employee.getLastname());
                    db.put("name", employee.getName());
                    db.put("middleName", employee.getMiddleName());
                    db.put("position", employee.getPosition());
                    db.put("orgUnitId", employee.getOrgUnitId());
                } else {
                    db.put("status", "NEW");
                }
            } else {
                db.put("status", "NO_EMAIL");
            }
            row.put("db", db);
            result.add(row);
        }
        return result;
    }

    public Map<String, Object> dryRun() {
        LdapTemplate ldap = getLdap();
        String ignoreOu = ignoreOu();
        List<AdUser> users = loadUsers(ldap, ignoreOu);
        long units = users.stream()
                .map(user -> String.join("/", user.orgChain()))
                .distinct()
                .count();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("usersInAd", users.size());
        result.put("unitsInAd", units);
        result.put("databaseUnits", orgUnitRepository.count().block());
        result.put("databaseEmployees", employeeRepository.count().block());
        result.put("write", false);
        return result;
    }

    private int detachMissing(Set<String> seenEmails) {
        int detached = 0;
        List<Employee> all = employeeRepository.findAll().collectList().block();
        if (all == null) {
            return 0;
        }
        for (Employee employee : all) {
            if (employee.getEmail() == null || employee.getOrgUnitId() == null
                    || seenEmails.contains(employee.getEmail().toLowerCase())) {
                continue;
            }
            OrgUnit unit = orgUnitRepository.findById(employee.getOrgUnitId()).block();
            if (unit != null && unit.getLdapDn() != null) {
                employee.setOrgUnitId(null);
                employee.setDepartmentId(0);
                employee.setDivisionId(0);
                employeeRepository.save(employee).block();
                detached++;
            }
        }
        return detached;
    }

    private int deactivateMissingUnits(Set<Long> seenUnits) {
        int deactivated = 0;
        List<OrgUnit> all = orgUnitRepository.findAll().collectList().block();
        if (all == null) {
            return 0;
        }
        for (OrgUnit unit : all) {
            if (unit.getLdapDn() != null && unit.isActive() && !seenUnits.contains(unit.getId())) {
                unit.setActive(false);
                orgUnitRepository.save(unit).block();
                deactivated++;
            }
        }
        return deactivated;
    }

    private void addPathIds(String path, Set<Long> target) {
        if (path == null) {
            return;
        }
        for (String part : path.split("/")) {
            if (!part.isBlank()) {
                target.add(Long.parseLong(part));
            }
        }
    }

    private List<AdUser> loadUsers(LdapTemplate ldap, String ignoreOu) {
        SearchControls controls = new SearchControls();
        controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
        controls.setReturningAttributes(new String[]{
                "distinguishedName", "mail", "cn", "givenName", "sn", "middleName",
                "title", "telephoneNumber", "mobile", "otherTelephone"
        });
        String filter = "(&(objectCategory=person)(mail=*)(telephoneNumber=*)"
                + "(|(&(objectClass=user)(givenName=*)(sn=*)"
                + "(!(userAccountControl:1.2.840.113556.1.4.803:=2)))"
                + "(objectClass=contact)))";
        return ldap.search("", filter, controls, (ContextMapper<AdUser>) ctx -> {
            DirContextOperations context = (DirContextOperations) ctx;
            String dn = context.getNameInNamespace();
            String[] fio = parseCn(context.getStringAttribute("cn"));
            return new AdUser(
                    dn,
                    context.getStringAttribute("mail"),
                    firstNonBlank(context.getStringAttribute("givenName"), fio[1]),
                    firstNonBlank(context.getStringAttribute("sn"), fio[0]),
                    firstNonBlank(context.getStringAttribute("middleName"), fio[2]),
                    context.getStringAttribute("title"),
                    context.getStringAttribute("telephoneNumber"),
                    firstNonBlank(context.getStringAttribute("mobile"),
                            firstOf(context.getStringAttributes("otherTelephone"))),
                    DnParser.ous(dn, ignoreOu),
                    DnParser.ouDns(dn, ignoreOu)
            );
        });
    }

    private String ignoreOu() {
        Map<String, String> config = appSettingsService.getLdapConfig().block();
        return config == null ? "ФЦПСР" : config.getOrDefault("ldap.ignore.ou", "ФЦПСР");
    }

    private LdapTemplate getLdap() {
        LdapTemplate template = dynamicLdap.createTemplate();
        if (template == null) {
            throw new IllegalStateException("LDAP не настроен или отключен");
        }
        return template;
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }

    private String firstOf(String[] values) {
        return values != null && values.length > 0 ? values[0] : null;
    }

    private String[] parseCn(String cn) {
        if (cn == null || cn.isBlank()) {
            return new String[]{null, null, null};
        }
        String[] parts = cn.trim().split("\\s+");
        return new String[]{
                parts.length > 0 ? parts[0] : null,
                parts.length > 1 ? parts[1] : null,
                parts.length > 2 ? parts[2] : null
        };
    }

    public record AdUser(
            String dn,
            String email,
            String firstName,
            String lastName,
            String middleName,
            String position,
            String phone,
            String personalPhone,
            List<String> orgChain,
            List<String> orgDns
    ) {
        public String fullName() {
            StringBuilder builder = new StringBuilder();
            for (String part : new String[]{lastName, firstName, middleName}) {
                if (part != null && !part.isBlank()) {
                    if (!builder.isEmpty()) {
                        builder.append(' ');
                    }
                    builder.append(part.trim());
                }
            }
            return builder.toString();
        }
    }
}
