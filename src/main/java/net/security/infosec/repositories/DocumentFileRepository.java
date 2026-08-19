package net.security.infosec.repositories;

import net.security.infosec.models.entity.DocumentFile;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import java.util.UUID;

public interface DocumentFileRepository extends ReactiveCrudRepository<DocumentFile, UUID> {
}
