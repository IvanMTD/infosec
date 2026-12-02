package net.security.infosec.models.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;

/**
 * Узел организационного дерева: одновременно подразделение справочника
 * и область доступа к рабочим разделам.
 */
@Data
@NoArgsConstructor
@Table("org_unit")
public class OrgUnit {
    @Id
    private long id;
    private Long parentId;
    private String path = "";
    private int depth;
    private String title;
    private String description;
    private int number;
    private String ldapDn;
    private String ldapGuid;
    private String legacyCode;
    private boolean securityUnit;
    private boolean active = true;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @Transient
    private Long newParentId;

    public boolean isRoot() {
        return parentId == null;
    }
}
