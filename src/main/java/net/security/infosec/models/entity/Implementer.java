package net.security.infosec.models.entity;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import net.security.infosec.models.dto.ImplementerDataTransferObject;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@Data
@RequiredArgsConstructor
@Table("implementer")
public class Implementer implements UserDetails {
    @Id
    private int id;
    private String email;
    private String password;
    private String firstname;
    private String middleName;
    private String lastname;
    private String officePosition;
    private Role role;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    private String authSource = "LOCAL";
    private String ldapDn;
    private String ldapLogin;
    private LocalDateTime ldapLinkedAt;
    private LocalTime workDayEnd;
    private boolean enabled = true;

    @Transient
    private String orgUnitTitle;

    public Implementer(ImplementerDataTransferObject dto){
        setEmail(dto.getEmail());
        setPassword(dto.getPassword());
        setFirstname(dto.getFirstname());
        setMiddleName(dto.getMiddleName());
        setLastname(dto.getLastname());
        setOfficePosition(dto.getOfficePosition());
        setRole(dto.getRole());
        setDepartmentRole(dto.getDepartmentRole());
        setOrgUnitId(dto.getOrgUnitId());
        setWorkDayEnd(dto.getWorkDayEnd());
    }

    public Implementer update(ImplementerDataTransferObject implementerDTO) {
        setFirstname(implementerDTO.getFirstname());
        setMiddleName(implementerDTO.getMiddleName());
        setLastname(implementerDTO.getLastname());
        setOfficePosition(implementerDTO.getOfficePosition());
        setRole(implementerDTO.getRole());
        setDepartmentRole(implementerDTO.getDepartmentRole());
        setOrgUnitId(implementerDTO.getOrgUnitId());
        setWorkDayEnd(implementerDTO.getWorkDayEnd());
        return this;
    }

    public void addTask(Task task){
        // связь через task.implementerId — поле taskIds удалено
    }

    public String getFullName(){
        return lastname + " " + firstname + " " + middleName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> list = new ArrayList<>();
        list.add(new SimpleGrantedAuthority("ROLE_" + getRole().toString()));
        return list;
    }

    @Override
    public String getUsername() {
        return getEmail();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
