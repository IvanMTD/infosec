package net.security.infosec.models.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import net.security.infosec.models.entity.OrgUnit;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
public class OrgUnitNode {
    private long id;
    private Long parentId;
    private String title;
    private String description;
    private int number;
    private int depth;
    private String path;
    private boolean securityUnit;
    private boolean active;
    private List<EmployeeDTO> employees = new ArrayList<>();
    private List<OrgUnitNode> children = new ArrayList<>();

    public OrgUnitNode(OrgUnit unit) {
        this.id = unit.getId();
        this.parentId = unit.getParentId();
        this.title = unit.getTitle();
        this.description = unit.getDescription();
        this.number = unit.getNumber();
        this.depth = unit.getDepth();
        this.path = unit.getPath();
        this.securityUnit = unit.isSecurityUnit();
        this.active = unit.isActive();
    }

    public void addChild(OrgUnitNode child) {
        children.add(child);
    }

    public void addEmployee(EmployeeDTO employee) {
        employees.add(employee);
    }

    public int getEmployeeCount() {
        return employees.size();
    }

    public int getTotalEmployeeCount() {
        int total = employees.size();
        for (OrgUnitNode child : children) {
            total += child.getTotalEmployeeCount();
        }
        return total;
    }
}
