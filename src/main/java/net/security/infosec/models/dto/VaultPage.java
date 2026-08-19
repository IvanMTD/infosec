package net.security.infosec.models.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import net.security.infosec.models.entity.EcpCertificate;

import java.util.List;

@Data
@AllArgsConstructor
public class VaultPage {
    private List<EcpCertificate> content;
    private int page;
    private int totalPages;
    private long totalCount;
}
