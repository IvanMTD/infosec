package net.security.infosec.models.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import net.security.infosec.models.entity.Category;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Trouble;

@Data
@RequiredArgsConstructor
public class TicketDataTransferObject {

    private int id;

    @NotBlank(message = "not empty")
    private String name;
    @NotBlank(message = "not empty")
    private String description;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    private int categoryId;

    public TicketDataTransferObject(Category category) {
        setId(category.getId());
        setName(category.getName());
        setDescription(category.getDescription());
        setDepartmentRole(category.getDepartmentRole());
        setOrgUnitId(category.getOrgUnitId());
    }

    public TicketDataTransferObject(Trouble trouble) {
        setId(trouble.getId());
        setName(trouble.getName());
        setDescription(trouble.getDescription());
        setCategoryId(trouble.getCategoryId());
        setDepartmentRole(trouble.getDepartmentRole());
        setOrgUnitId(trouble.getOrgUnitId());
    }
}
