package net.security.infosec.component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.ImplementerRepository;
import net.security.infosec.services.OrgUnitService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {
    private final ImplementerRepository implementerRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrgUnitService orgUnitService;

    @Value("${ADMIN_EMAIL:admin@security.net}")
    private String adminEmail;
    @Value("${ADMIN_PASSWORD:Admin_123!}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        Long count = implementerRepository.count().block();
        if (count != null && count > 0) {
            return;
        }
        Implementer admin = new Implementer();
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setFirstname("Администратор");
        admin.setLastname("Системы");
        admin.setMiddleName("");
        admin.setOfficePosition("Администратор");
        admin.setRole(Role.ADMIN);
        admin.setDepartmentRole(DepartmentRole.ALL);
        admin.setAuthSource("LOCAL");
        Long rootId = orgUnitService.getRoot().map(OrgUnit::getId).defaultIfEmpty(0L).block();
        admin.setOrgUnitId(rootId != null && rootId > 0 ? rootId : null);
        admin.setEnabled(true);
        implementerRepository.save(admin).block();
        log.info("Создан администратор по умолчанию: {}", adminEmail);
    }
}
