package net.security.infosec.repositories;

import net.security.infosec.models.entity.Task;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

public interface TaskRepository extends ReactiveCrudRepository<Task,Integer> {
    Flux<Task> findAllByIdIn(Set<Integer> ids);
    Flux<Task> findAllByImplementerId(Integer implementerId);
    Flux<Task> findTasksByExecuteDateAfter(LocalDate date);
    Flux<Task> findTasksByExecuteDate(LocalDate date);
    Flux<Task> findAllByExecuteDateBetween(LocalDate begin, LocalDate end);
    Flux<Task> findAllByInitiatorId(Integer initiatorId);
    Flux<Task> findAllByInitiatorIdAndTaskType(Integer initiatorId, String taskType);
    Flux<Task> findAllByTaskType(String taskType);
    Flux<Task> findAllByAssignedAtBetween(LocalDateTime begin, LocalDateTime end);
    Flux<Task> findAllByInitiatorIdAndAssignedAtBetween(Integer initiatorId, LocalDateTime begin, LocalDateTime end);
}
