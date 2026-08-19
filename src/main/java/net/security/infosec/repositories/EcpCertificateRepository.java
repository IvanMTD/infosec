package net.security.infosec.repositories;

import net.security.infosec.models.entity.EcpCertificate;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import java.util.UUID;

public interface EcpCertificateRepository extends ReactiveCrudRepository<EcpCertificate, UUID> {
}
