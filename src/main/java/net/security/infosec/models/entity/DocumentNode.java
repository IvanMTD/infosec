package net.security.infosec.models.entity;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@RequiredArgsConstructor
@Table("document_node")
public class DocumentNode {
    @Id
    private UUID id;
    private String name;
    private UUID parentId;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    private DocumentVisibility visibility;
    private int creatorId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
