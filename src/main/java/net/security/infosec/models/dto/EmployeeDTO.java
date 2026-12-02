package net.security.infosec.models.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import net.security.infosec.models.entity.Employee;

@Data
@NoArgsConstructor
public class EmployeeDTO {
    private long id;

    private String name;
    private String middleName;
    private String lastname;
    private String position;
    private long departmentId;
    private long divisionId;
    private Long orgUnitId;
    private String cabinet;
    private String address;
    private String phone;
    private String personalPhone;
    private String email;
    private int number;

    public EmployeeDTO(Employee employee) {
        setId(employee.getId());
        setName(employee.getName());
        setMiddleName(employee.getMiddleName());
        setLastname(employee.getLastname());
        setPosition(employee.getPosition());
        setCabinet(employee.getCabinet());
        setAddress(employee.getAddress());
        setPhone(employee.getPhone());
        setPersonalPhone(employee.getPersonalPhone());
        setEmail(employee.getEmail());
        setDivisionId(employee.getDivisionId());
        setDepartmentId(employee.getDepartmentId());
        setOrgUnitId(employee.getOrgUnitId());
        setNumber(employee.getNumber());
    }

    public String getFullName(){
        StringBuilder builder = new StringBuilder();
        appendPart(builder, lastname);
        appendPart(builder, name);
        appendPart(builder, middleName);
        return builder.toString();
    }

    private void appendPart(StringBuilder builder, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(' ');
        }
        builder.append(value.trim());
    }
}
