package net.security.infosec.models.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Data
@NoArgsConstructor
@Table("account_merge_audit")
public class AccountMergeAudit {
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    @Id
    private Long id;
    private int implementerId;
    private String email;
    private String ldapDn;
    private String ldapLogin;
    private LocalDateTime mergedAt;
    private boolean resolved;
    private LocalDateTime resolvedAt;
    private String note;

    public String getMergedAtFormatted() {
        return mergedAt == null ? "" : FORMATTER.format(mergedAt);
    }

    public String getResolvedAtFormatted() {
        return resolvedAt == null ? "" : FORMATTER.format(resolvedAt);
    }
}
