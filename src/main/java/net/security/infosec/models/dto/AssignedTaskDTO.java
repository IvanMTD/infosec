package net.security.infosec.models.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssignedTaskDTO {
    private int id;
    private String title;
    private String description;
    private LocalDateTime assignedAt;
    private LocalDate deadline;
    private String taskType;
    private boolean accepted;
    private boolean closed;
    private boolean closedByInitiator;
    private int initiatorId;
    private String initiatorName;
    private int implementerId;
    private String implementerName;
    private String urgencyColor;
    private String comment;
}
