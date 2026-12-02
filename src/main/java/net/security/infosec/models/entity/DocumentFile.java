package net.security.infosec.models.entity;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@RequiredArgsConstructor
@Table("document_file")
public class DocumentFile {
    @Id
    private UUID id;
    private String name;
    private String objectName;
    private String description;
    private UUID nodeId;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    private String mimeType;
    private long size;
    private int creatorId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
