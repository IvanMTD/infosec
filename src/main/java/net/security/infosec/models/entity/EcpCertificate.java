package net.security.infosec.models.entity;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@RequiredArgsConstructor
@Table("ecp_certificate")
public class EcpCertificate {
    @Id
    private UUID id;
    private Long orgUnitId;
    private String fullName;
    private String surname;
    private String givenName;
    private String email;
    private String snils;
    private String ogrn;
    private String organization;
    private String position;
    private String region;
    private String country;
    private String subject;
    private String issuer;
    private String serialNumber;
    private LocalDate issueDate;
    private LocalDate expirationDate;
    private String privateKeyPath;
    private String publicKeyPath;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
