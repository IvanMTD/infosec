package net.security.infosec.models.dto;

import net.security.infosec.models.entity.OrgUnit;

import java.util.Set;

/**
 * Разрешённая область пользователя, посчитанная по дереву org_unit.
 * content — документы, заявки, категории; people — справочник сотрудников;
 * ecp — сертификаты ЭЦП.
 */
public record OrgScope(
        boolean allContent,
        boolean allPeople,
        boolean allEcp,
        Set<Long> contentUnits,
        Set<Long> peopleUnits,
        Set<Long> ecpUnits,
        OrgUnit ownUnit
) {
    public static OrgScope empty() {
        return new OrgScope(false, false, false, Set.of(), Set.of(), Set.of(), null);
    }

    public boolean canViewContent(Long unitId) {
        return allContent || unitId == null || contentUnits.contains(unitId);
    }

    public boolean canViewPeople(Long unitId) {
        return allPeople || (unitId != null && peopleUnits.contains(unitId));
    }

    public boolean canViewEcp(Long unitId) {
        return allEcp || (unitId != null && ecpUnits.contains(unitId));
    }

    public boolean canManageContent(Long unitId) {
        return allContent || (unitId != null && contentUnits.contains(unitId));
    }
}
