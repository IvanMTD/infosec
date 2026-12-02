package net.security.infosec.component;

import lombok.RequiredArgsConstructor;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import net.security.infosec.services.OrgTreeCache;
import org.springframework.stereotype.Component;

@Component("securityCheck")
@RequiredArgsConstructor
public class SecurityCheck {

    private final OrgTreeCache orgTreeCache;

    public boolean canManageSystems(Implementer user) {
        if (user == null) return false;
        if (user.getRole() == Role.ADMIN) return true;
        return user.getRole().isManager() && orgTreeCache.isSecurityUnit(user.getOrgUnitId());
    }

    public boolean canAccessVault(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN || user.getRole() == Role.MANAGER_ADN_KEP;
    }

    public boolean canAccessDocuments(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN
                || user.getRole().isManager()
                || user.getRole() == Role.WORKER;
    }

    public boolean canCreateDocuments(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN || user.getRole().isManager();
    }
}
