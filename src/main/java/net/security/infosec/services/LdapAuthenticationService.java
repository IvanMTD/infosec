package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.Employee;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.LdapUser;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.EmployeeRepository;
import net.security.infosec.repositories.ImplementerRepository;
import net.security.infosec.utils.DnParser;
import org.springframework.ldap.core.ContextMapper;
import org.springframework.ldap.core.DirContextOperations;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.core.support.LdapContextSource;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import javax.naming.directory.SearchControls;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class LdapAuthenticationService {

    private static final int ACCOUNT_DISABLED = 0x0002;

    private final DynamicLdapTemplate dynamicLdap;
    private final AppSettingsService appSettingsService;
    private final ImplementerRepository implementerRepository;
    private final EmployeeRepository employeeRepository;
    private final OrgUnitService orgUnitService;
    private final AccountMergeAuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public Mono<Implementer> authenticate(String login, String password) {
        return Mono.fromCallable(() -> findAndBind(login, password))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(this::linkOrCreate);
    }

    private LdapUser findAndBind(String login, String password) {
        LdapTemplate template = dynamicLdap.createTemplate();
        if (template == null) {
            throw new LdapUnavailableException("LDAP не настроен или выключен");
        }
        String ignoreOu = appSettingsService.getLdapConfig()
                .map(config -> config.getOrDefault("ldap.ignore.ou", "ФЦПСР"))
                .block();

        String escaped = DnParser.escapeFilter(login);
        String filter = "(&(objectCategory=person)(|(mail=" + escaped + ")"
                + "(userPrincipalName=" + escaped + ")(sAMAccountName=" + escaped + ")))";

        SearchControls controls = new SearchControls();
        controls.setSearchScope(SearchControls.SUBTREE_SCOPE);
        controls.setCountLimit(10);
        controls.setReturningAttributes(new String[]{
                "distinguishedName", "mail", "userPrincipalName", "sAMAccountName",
                "cn", "givenName", "sn", "middleName", "title",
                "telephoneNumber", "mobile", "otherTelephone",
                "userAccountControl", "lockoutTime"
        });

        List<LdapUser> users;
        try {
            users = template.search("", filter, controls,
                    (ContextMapper<LdapUser>) context -> mapUser((DirContextOperations) context, ignoreOu));
        } catch (Exception e) {
            log.warn("Ошибка поиска в LDAP: {}", e.getMessage());
            throw new LdapUnavailableException("LDAP недоступен: " + e.getMessage(), e);
        }

        if (users.isEmpty()) {
            throw new BadCredentialsException("Неверный логин или пароль");
        }
        LdapUser user = pickExact(users, login);
        if ((user.userAccountControl() & ACCOUNT_DISABLED) != 0) {
            throw new DisabledException("Учётная запись в Active Directory отключена");
        }
        if (user.lockoutTime() > 0) {
            throw new DisabledException("Учётная запись в Active Directory заблокирована");
        }

        try {
            LdapContextSource source = dynamicLdap.createUserContextSource(user.dn(), password);
            var context = source.getContext(user.dn(), password);
            context.close();
        } catch (javax.naming.AuthenticationException e) {
            throw new BadCredentialsException("Неверный логин или пароль");
        } catch (Exception e) {
            log.warn("Ошибка bind в LDAP для {}: {}", user.login(), e.getMessage());
            throw new LdapUnavailableException("LDAP недоступен: " + e.getMessage(), e);
        }
        return user;
    }

    private LdapUser pickExact(List<LdapUser> users, String login) {
        if (users.size() == 1) {
            return users.get(0);
        }
        return users.stream()
                .filter(user -> user.email() != null && user.email().equalsIgnoreCase(login))
                .findFirst()
                .orElseGet(() -> users.get(0));
    }

    private LdapUser mapUser(DirContextOperations context, String ignoreOu) {
        String dn = context.getNameInNamespace();
        String email = firstNonBlank(context.getStringAttribute("mail"),
                context.getStringAttribute("userPrincipalName"));
        String login = context.getStringAttribute("sAMAccountName");
        String personalPhone = firstNonBlank(context.getStringAttribute("mobile"),
                firstOf(context.getStringAttributes("otherTelephone")));
        String[] fio = parseCn(context.getStringAttribute("cn"));
        int uac = parseSafe(context.getStringAttribute("userAccountControl"), -1);
        long lockout = parseLongSafe(context.getStringAttribute("lockoutTime"));
        return new LdapUser(
                dn,
                email,
                login,
                firstNonBlank(context.getStringAttribute("givenName"), fio[1]),
                firstNonBlank(context.getStringAttribute("sn"), fio[0]),
                firstNonBlank(context.getStringAttribute("middleName"), fio[2]),
                context.getStringAttribute("title"),
                context.getStringAttribute("telephoneNumber"),
                personalPhone,
                uac,
                lockout,
                DnParser.ous(dn, ignoreOu),
                DnParser.ouDns(dn, ignoreOu)
        );
    }

    private Mono<Implementer> linkOrCreate(LdapUser user) {
        if (user.email() == null || user.email().isBlank()) {
            return Mono.error(new LdapAccountConflictException(
                    "В учётной записи Active Directory не заполнена почта"));
        }
        List<String> chain = user.orgChain().isEmpty() ? List.of("Администрация") : user.orgChain();
        String leafDn = user.orgDns() == null || user.orgDns().isEmpty() ? null : user.orgDns().get(0);
        return orgUnitService.resolveByLdap(chain, leafDn, null)
                .flatMap(unit -> implementerRepository.findByEmailIgnoreCase(user.email())
                        .flatMap(existing -> merge(existing, user, unit))
                        .switchIfEmpty(Mono.defer(() -> create(user, unit))))
                .flatMap(implementer -> syncEmployee(implementer, user).thenReturn(implementer));
    }

    private Mono<Implementer> merge(Implementer existing, LdapUser user, OrgUnit unit) {
        if (!existing.isEnabled()) {
            return Mono.error(new DisabledException("Пользователь заблокирован в системе"));
        }
        if (existing.getRole() == Role.ADMIN) {
            return auditService.logMerge(existing, user, "CONFLICT_ADMIN: администратор не связывается с AD")
                    .then(Mono.error(new LdapAccountConflictException(
                            "Учётная запись администратора не может быть связана с Active Directory")));
        }
        if ("LDAP".equalsIgnoreCase(existing.getAuthSource())
                && existing.getLdapDn() != null
                && !existing.getLdapDn().equalsIgnoreCase(user.dn())) {
            return auditService.logMerge(existing, user, "CONFLICT_DN: учётная запись уже связана с другим DN")
                    .then(Mono.error(new LdapAccountConflictException(
                            "Учётная запись уже связана с другим пользователем Active Directory")));
        }

        boolean wasLocal = !"LDAP".equalsIgnoreCase(existing.getAuthSource());
        applyUser(existing, user, unit);
        existing.setAuthSource("LDAP");
        existing.setLdapDn(user.dn());
        existing.setLdapLogin(user.login());
        existing.setLdapLinkedAt(LocalDateTime.now());
        return implementerRepository.save(existing)
                .flatMap(saved -> wasLocal
                        ? auditService.logMerge(saved, user, "Автоматическая привязка по email").thenReturn(saved)
                        : Mono.just(saved));
    }

    private Mono<Implementer> create(LdapUser user, OrgUnit unit) {
        Implementer implementer = new Implementer();
        applyUser(implementer, user, unit);
        implementer.setEmail(user.email().trim());
        implementer.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        implementer.setRole(Role.WORKER);
        implementer.setAuthSource("LDAP");
        implementer.setLdapDn(user.dn());
        implementer.setLdapLogin(user.login());
        implementer.setLdapLinkedAt(LocalDateTime.now());
        implementer.setEnabled(true);
        return implementerRepository.save(implementer);
    }

    private void applyUser(Implementer implementer, LdapUser user, OrgUnit unit) {
        if (user.firstName() != null) implementer.setFirstname(user.firstName());
        if (user.lastName() != null) implementer.setLastname(user.lastName());
        if (user.middleName() != null) implementer.setMiddleName(user.middleName());
        if (user.position() != null) implementer.setOfficePosition(user.position());
        if (unit != null) implementer.setOrgUnitId(unit.getId());
    }

    private Mono<Void> syncEmployee(Implementer implementer, LdapUser user) {
        return employeeRepository.findByEmailIgnoreCase(user.email()).next()
                .flatMap(employee -> {
                    applyEmployee(employee, implementer, user);
                    return employeeRepository.save(employee);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    Employee employee = new Employee();
                    applyEmployee(employee, implementer, user);
                    employee.setNumber(0);
                    return employeeRepository.save(employee);
                }))
                .then();
    }

    private void applyEmployee(Employee employee, Implementer implementer, LdapUser user) {
        employee.setEmail(user.email());
        employee.setLastname(user.lastName());
        employee.setName(user.firstName());
        employee.setMiddleName(user.middleName());
        employee.setPosition(user.position());
        employee.setPhone(user.phone());
        employee.setPersonalPhone(user.personalPhone());
        employee.setOrgUnitId(implementer.getOrgUnitId());
        employee.setDepartmentId(0);
        employee.setDivisionId(0);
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

    private int parseSafe(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private long parseLongSafe(String value) {
        try {
            return value == null ? 0L : Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
