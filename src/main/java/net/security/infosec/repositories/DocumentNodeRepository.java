package net.security.infosec.repositories;

import net.security.infosec.models.entity.DocumentNode;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

import java.util.UUID;

public interface DocumentNodeRepository extends ReactiveCrudRepository<DocumentNode, UUID> {
}
