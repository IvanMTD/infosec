package net.security.infosec.models.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class CertificateInfo {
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
}
