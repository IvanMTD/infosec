package net.security.infosec.models.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Data
@NoArgsConstructor
@Table("audit_log")
public class AuditLog {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    @Id
    private Long id;
    private LocalDateTime eventTime;
    private String eventType;
    private String category;
    private Integer actorId;
    private String actorEmail;
    private String actorName;
    private String actorRole;
    private String authSource;
    private String action;
    private String httpMethod;
    private String path;
    private String entityType;
    private String entityId;
    private String details;
    private String ip;
    private String userAgent;
    private boolean success = true;
    private String error;

    public String getEventTimeFormatted() {
        return eventTime == null ? "" : FORMATTER.format(eventTime);
    }

    public String getActorDisplay() {
        if (actorName != null && !actorName.isBlank()) {
            return actorName;
        }
        return actorEmail == null ? "—" : actorEmail;
    }
}
