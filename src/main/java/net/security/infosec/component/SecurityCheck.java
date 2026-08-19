package net.security.infosec.component;

import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import org.springframework.stereotype.Component;

@Component("securityCheck")
public class SecurityCheck {

    public boolean canManageSystems(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN || user.getDepartmentRole() == DepartmentRole.IB;
    }

    public boolean canAccessVault(Implementer user) {
        if (user == null) return false;
        if (user.getRole() == Role.ADMIN) return true;
        return user.getRole() == Role.MANAGER && user.getDepartmentRole() == DepartmentRole.IB;
    }

    public boolean canAccessDocuments(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN
                || user.getRole() == Role.MANAGER
                || user.getRole() == Role.WORKER;
    }

    public boolean canCreateDocuments(Implementer user) {
        if (user == null) return false;
        return user.getRole() == Role.ADMIN || user.getRole() == Role.MANAGER;
    }
}
