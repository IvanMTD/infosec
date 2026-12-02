package net.security.infosec.models.entity;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import net.security.infosec.models.dto.TicketDataTransferObject;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Data
@RequiredArgsConstructor
@Table("trouble")
public class Trouble {
    @Id
    private int id;
    /**
     * Описание модели
     */
    private String name;
    private String description;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    /**
     * Связные модели
     */
    private int categoryId;

    public Trouble(TicketDataTransferObject dto) {
        setName(dto.getName());
        setDescription(dto.getDescription());
        setCategoryId(dto.getCategoryId());
        setDepartmentRole(dto.getDepartmentRole());
        setOrgUnitId(dto.getOrgUnitId());
    }

    public Trouble update(TicketDataTransferObject ticketDTO) {
        setName(ticketDTO.getName());
        setDescription(ticketDTO.getDescription());
        setCategoryId(ticketDTO.getCategoryId());
        setDepartmentRole(ticketDTO.getDepartmentRole());
        setOrgUnitId(ticketDTO.getOrgUnitId());
        return this;
    }
}
