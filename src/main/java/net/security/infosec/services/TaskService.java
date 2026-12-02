package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.*;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Task;
import net.security.infosec.repositories.ImplementerRepository;
import net.security.infosec.repositories.TaskRepository;
import net.security.infosec.repositories.TroubleRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaskService {
    private static final long WORK_MINUTES_PER_DAY = 9 * 60; // 9-часовой рабочий день (9:00–18:00)

    private final TaskRepository taskRepository;
    private final ImplementerRepository implementerRepository;
    private final TroubleRepository troubleRepository;
    private final OrgTreeCache orgTreeCache;

    public Mono<Task> saveTask(TaskDataTransferObject dto){
        return taskRepository.save(new Task(dto));
    }

    public Flux<Task> getAll() {
        return taskRepository.findAll();
    }

    public Flux<Task> getImplementerTasksForWeek(Implementer implementer) {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfWeek() == DayOfWeek.SUNDAY){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        LocalDate weekStart = localDate;
        Flux<Task> fastCloseTasks = taskRepository.findTasksByExecuteDateAfter(weekStart).flatMap(task -> {
            if(task.getImplementerId() == implementer.getId() && "FAST_CLOSE".equals(task.getTaskType())){
                return Mono.just(task);
            }else{
                return Mono.empty();
            }
        });
        Flux<Task> assignedTasks = getClosedAssignedTasksForImplementer(implementer.getId())
                .filter(t -> t.getExecuteDate() != null && !t.getExecuteDate().isBefore(weekStart));
        return fastCloseTasks.mergeWith(assignedTasks).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Task> getImplementerTasksForMonth(Implementer implementer) {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfMonth() == 1){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        localDate = localDate.minusDays(1);
        LocalDate monthStart = localDate;
        Flux<Task> fastCloseTasks = taskRepository.findTasksByExecuteDateAfter(monthStart).flatMap(task -> {
            if(task.getImplementerId() == implementer.getId() && "FAST_CLOSE".equals(task.getTaskType())){
                return Mono.just(task);
            }else{
                return Mono.empty();
            }
        });
        Flux<Task> assignedTasks = getClosedAssignedTasksForImplementer(implementer.getId())
                .filter(t -> t.getExecuteDate() != null && !t.getExecuteDate().isBefore(monthStart));
        return fastCloseTasks.mergeWith(assignedTasks).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Task> getImplementerTasksForYear(Implementer implementer) {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfYear() == 1){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        localDate = localDate.minusDays(1);
        LocalDate yearStart = localDate;
        Flux<Task> fastCloseTasks = taskRepository.findTasksByExecuteDateAfter(yearStart).flatMap(task -> {
            if(task.getImplementerId() == implementer.getId() && "FAST_CLOSE".equals(task.getTaskType())){
                return Mono.just(task);
            }else{
                return Mono.empty();
            }
        });
        Flux<Task> assignedTasks = getClosedAssignedTasksForImplementer(implementer.getId())
                .filter(t -> t.getExecuteDate() != null && !t.getExecuteDate().isBefore(yearStart));
        return fastCloseTasks.mergeWith(assignedTasks).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Task> getImplementerTasksForDates(Implementer implementer, DateDTO dateDTO) {
        Flux<Task> fastCloseTasks = taskRepository.findAllByExecuteDateBetween(dateDTO.getBegin(), dateDTO.getEnd()).flatMap(task -> {
            if(task.getImplementerId() == implementer.getId() && "FAST_CLOSE".equals(task.getTaskType())){
                return Mono.just(task);
            }else{
                return Mono.empty();
            }
        });
        Flux<Task> assignedTasks = getClosedAssignedTasksForImplementer(implementer.getId())
                .filter(t -> t.getExecuteDate() != null
                        && !t.getExecuteDate().isBefore(dateDTO.getBegin())
                        && !t.getExecuteDate().isAfter(dateDTO.getEnd()));
        return fastCloseTasks.mergeWith(assignedTasks).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Task> getWeek() {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfWeek() == DayOfWeek.SUNDAY){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        return getAllClosedTasksAfter(localDate);
    }

    public Flux<Task> getMonth() {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfMonth() == 1){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        localDate = localDate.minusDays(1);
        return getAllClosedTasksAfter(localDate);
    }

    public Flux<Task> getYear() {
        LocalDate localDate = LocalDate.now();
        boolean over = false;
        while (!over){
            if(localDate.getDayOfYear() == 1){
                over = true;
            }else{
                localDate = localDate.minusDays(1);
            }
        }
        localDate = localDate.minusDays(1);
        return getAllClosedTasksAfter(localDate);
    }

    public Flux<Task> getFromDate(DateDTO dateDTO) {
        Flux<Task> fastClose = taskRepository.findAllByExecuteDateBetween(dateDTO.getBegin(), dateDTO.getEnd())
                .filter(t -> "FAST_CLOSE".equals(t.getTaskType()));
        Flux<Task> assigned = taskRepository.findAllByTaskType("ASSIGNED")
                .filter(t -> t.isClosed() && !t.isClosedByInitiator())
                .filter(t -> t.getExecuteDate() != null
                        && !t.getExecuteDate().isBefore(dateDTO.getBegin())
                        && !t.getExecuteDate().isAfter(dateDTO.getEnd()));
        return fastClose.mergeWith(assigned).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    private Flux<Task> getAllClosedTasksAfter(LocalDate after) {
        Flux<Task> fastClose = taskRepository.findTasksByExecuteDateAfter(after)
                .filter(t -> "FAST_CLOSE".equals(t.getTaskType()));
        Flux<Task> assigned = taskRepository.findAllByTaskType("ASSIGNED")
                .filter(t -> t.isClosed() && !t.isClosedByInitiator())
                .filter(t -> t.getExecuteDate() != null && !t.getExecuteDate().isBefore(after));
        return fastClose.mergeWith(assigned).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate, Comparator.nullsLast(Comparator.reverseOrder()))).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Task> getImplementerTasks(Implementer implementer) {
        return taskRepository.findAllByImplementerId(implementer.getId()).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate).reversed()).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Mono<Task> getTaskById(Integer taskId) {
        return taskRepository.findById(taskId);
    }

    public Flux<Task> getTasksByLocalDate(LocalDate localDate) {
        return taskRepository.findTasksByExecuteDate(localDate).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Task::getExecuteDate).reversed()).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Mono<TaskDTO> getTaskDTO(int tid) {
        return taskRepository.findById(tid).flatMap(task -> {
            TaskDTO taskDTO = new TaskDTO(task);
            return Mono.just(taskDTO);
        });
    }

    public Mono<Task> updateTask(TaskDTO taskDTO) {
        return taskRepository.findById(taskDTO.getId()).flatMap(task -> {
            task.update(taskDTO);
            return taskRepository.save(task);
        });
    }

    /* ==================== KPI ==================== */
    public Flux<KpiEntry> getKpiData(Implementer currentUser, Long unitId, int employeeId, LocalDate from, LocalDate to) {
        return taskRepository.findAll()
            .filter(t -> "FAST_CLOSE".equals(t.getTaskType())
                    || ("ASSIGNED".equals(t.getTaskType()) && t.isClosed() && !t.isClosedByInitiator()))
            .filter(t -> t.getStartTime() != null && t.getEndTime() != null
                && t.getStartTime().isBefore(t.getEndTime())
                && !t.getStartTime().toLocalDate().isAfter(to)
                && !t.getEndTime().toLocalDate().isBefore(from))
            .filter(t -> {
                if (employeeId > 0) return t.getImplementerId() == employeeId;
                return true;
            })
            .flatMap(task -> {
                LocalDate startDate = task.getStartTime().toLocalDate();
                LocalDate endDate = task.getEndTime().toLocalDate();
                LocalTime startTime = task.getStartTime().toLocalTime();
                LocalTime endTime = task.getEndTime().toLocalTime();
                long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;

                return implementerRepository.findById(task.getImplementerId())
                    .flatMapMany(implementer -> {
                        if (!orgTreeCache.canViewContent(currentUser, implementer.getOrgUnitId())) {
                            return Flux.empty();
                        }
                        if (unitId != null && !unitId.equals(implementer.getOrgUnitId())) {
                            return Flux.empty();
                        }
                        LocalTime workDayEnd = implementer.getWorkDayEnd() != null
                            ? implementer.getWorkDayEnd()
                            : LocalTime.of(18, 0);
                        LocalTime workDayStart = workDayEnd.minusHours(9);

                        return troubleRepository.findById(task.getTroubleId())
                            .defaultIfEmpty(new net.security.infosec.models.entity.Trouble())
                            .flatMapMany(trouble -> {
                                List<KpiEntry> entries = new ArrayList<>();
                                String troubleName = trouble.getName() != null ? trouble.getName() : "";
                                for (long i = 0; i < days; i++) {
                                    LocalDate date = startDate.plusDays(i);
                                    if (date.isBefore(from) || date.isAfter(to)) continue;

                                    long dayMinutes;
                                    if (days == 1) {
                                        dayMinutes = overlapMinutes(startTime, endTime, workDayStart, workDayEnd);
                                    } else if (i == 0) {
                                        dayMinutes = overlapMinutes(startTime, workDayEnd, workDayStart, workDayEnd);
                                    } else if (i == days - 1) {
                                        dayMinutes = overlapMinutes(workDayStart, endTime, workDayStart, workDayEnd);
                                    } else {
                                        dayMinutes = WORK_MINUTES_PER_DAY;
                                    }

                                    if (dayMinutes > 0) {
                                        entries.add(new KpiEntry(
                                            task.getImplementerId(),
                                            implementer.getFullName(),
                                            date,
                                            task.getTroubleId(),
                                            troubleName,
                                            "",
                                            dayMinutes
                                        ));
                                    }
                                }
                                return Flux.fromIterable(entries);
                            });
                    });
            });
    }

    private long overlapMinutes(LocalTime from, LocalTime to, LocalTime workStart, LocalTime workEnd) {
        LocalTime effectiveFrom = from.isAfter(workStart) ? from : workStart;
        LocalTime effectiveTo = to.isBefore(workEnd) ? to : workEnd;
        if (!effectiveFrom.isBefore(effectiveTo)) return 0;
        return ChronoUnit.MINUTES.between(effectiveFrom, effectiveTo);
    }

    /* ==================== ASSIGNED TASKS ==================== */

    public Flux<AssignedTaskDTO> createAssignedTask(CreateTaskRequest request, int initiatorId) {
        LocalDateTime now = LocalDateTime.now();
        return Flux.fromIterable(request.getImplementerIds())
                .flatMap(implId -> {
                    Task task = new Task();
                    task.setTitle(request.getTitle());
                    task.setDescription(request.getDescription());
                    task.setTroubleId(request.getTroubleId());
                    task.setImplementerId(implId);
                    task.setInitiatorId(initiatorId);
                    task.setAssignedAt(now);
                    task.setStartTime(now);
                    task.setDeadline(request.getDeadline());
                    task.setTaskType("ASSIGNED");
                    task.setExecuteDate(now.toLocalDate());
                    task.setAccepted(false);
                    task.setClosed(false);
                    return taskRepository.save(task).flatMap(this::buildAssignedTaskDTO);
                });
    }

    public Flux<AssignedTaskDTO> getAssignedTasks(int implementerId, String search, LocalDate dateFrom, LocalDate dateTo,
                                                   Integer initiatorId, String urgency, int page, int size) {
        Flux<Task> taskFlux = taskRepository.findAllByImplementerId(implementerId)
                .filter(t -> "ASSIGNED".equals(t.getTaskType()))
                .filter(t -> !t.isClosed());
        return filterAndPageTasks(taskFlux, search, dateFrom, dateTo, initiatorId, urgency, page, size);
    }

    public Flux<AssignedTaskDTO> getInitiatedTasks(int initiatorId, boolean closed, String search, LocalDate dateFrom,
                                                    LocalDate dateTo, Integer implementerId, String urgency, int page, int size) {
        Flux<Task> taskFlux = taskRepository.findAllByInitiatorIdAndTaskType(initiatorId, "ASSIGNED")
                .filter(t -> closed == t.isClosed())
                .filter(t -> !t.isClosedByInitiator());
        if (implementerId != null) {
            taskFlux = taskFlux.filter(t -> t.getImplementerId() == implementerId);
        }
        return filterAndPageTasks(taskFlux, search, dateFrom, dateTo, null, urgency, page, size);
    }

    private Flux<AssignedTaskDTO> filterAndPageTasks(Flux<Task> taskFlux, String search, LocalDate dateFrom, LocalDate dateTo,
                                                      Integer initiatorId, String urgency, int page, int size) {
        if (search != null && !search.isBlank()) {
            String lower = search.toLowerCase();
            taskFlux = taskFlux.filter(t ->
                    (t.getTitle() != null && t.getTitle().toLowerCase().contains(lower)) ||
                    (t.getDescription() != null && t.getDescription().toLowerCase().contains(lower)));
        }
        if (initiatorId != null) {
            taskFlux = taskFlux.filter(t -> t.getInitiatorId() == initiatorId);
        }
        if (dateFrom != null) {
            taskFlux = taskFlux.filter(t -> t.getAssignedAt() != null && !t.getAssignedAt().toLocalDate().isBefore(dateFrom));
        }
        if (dateTo != null) {
            taskFlux = taskFlux.filter(t -> t.getAssignedAt() != null && !t.getAssignedAt().toLocalDate().isAfter(dateTo));
        }
        return taskFlux.collectList().flatMapMany(tasks -> {
            List<Task> filtered = tasks;
            if (urgency != null) {
                filtered = tasks.stream().filter(t -> urgency.equals(computeUrgencyColor(t))).toList();
            }
            filtered = filtered.stream()
                    .sorted(Comparator.comparing(Task::getAssignedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .toList();
            return Flux.fromIterable(filtered).skip((long) page * size).take(size)
                    .flatMap(this::buildAssignedTaskDTO);
        });
    }

    public Mono<AssignedTaskDTO> getTaskDetail(int taskId) {
        return taskRepository.findById(taskId).flatMap(this::buildAssignedTaskDTO);
    }

    public Mono<AssignedTaskDTO> acceptTask(int taskId, int implementerId) {
        return taskRepository.findById(taskId).flatMap(task -> {
            if (task.getImplementerId() == implementerId) {
                task.setAccepted(true);
                task.setAcceptedAt(LocalDateTime.now());
                return taskRepository.save(task);
            }
            return Mono.just(task);
        }).flatMap(this::buildAssignedTaskDTO);
    }

    public Mono<AssignedTaskDTO> closeTask(int taskId, int closerId, String comment) {
        LocalDateTime now = LocalDateTime.now();
        return taskRepository.findById(taskId).flatMap(task -> {
            task.setClosed(true);
            task.setClosedAt(now);
            task.setEndTime(now);
            task.setExecuteDate(now.toLocalDate());
            task.setClosedByInitiator(task.getInitiatorId() == closerId);
            task.setComment(comment);
            return taskRepository.save(task);
        }).flatMap(this::buildAssignedTaskDTO);
    }

    public Flux<Implementer> getAvailableImplementers(int currentUserId) {
        return implementerRepository.findById(currentUserId).flatMapMany(currentUser ->
                implementerRepository.findAll()
                        .filter(impl -> impl.getId() != currentUserId)
                        .filter(impl -> orgTreeCache.canViewPeople(currentUser, impl.getOrgUnitId()))
        );
    }

    public Flux<Implementer> getInitiatorsForAssignedTasks(int implementerId) {
        return taskRepository.findAllByImplementerId(implementerId)
                .filter(t -> "ASSIGNED".equals(t.getTaskType()))
                .map(Task::getInitiatorId)
                .distinct()
                .collectList()
                .flatMapMany(ids -> implementerRepository.findAll()
                        .filter(impl -> ids.contains(impl.getId())));
    }

    public Flux<Implementer> getAssigneesForInitiatedTasks(int initiatorId) {
        return taskRepository.findAllByInitiatorIdAndTaskType(initiatorId, "ASSIGNED")
                .map(Task::getImplementerId)
                .distinct()
                .collectList()
                .flatMapMany(ids -> implementerRepository.findAll()
                        .filter(impl -> ids.contains(impl.getId())));
    }

    private Mono<AssignedTaskDTO> buildAssignedTaskDTO(Task task) {
        return implementerRepository.findById(task.getInitiatorId())
                .defaultIfEmpty(new Implementer())
                .flatMap(initiator ->
                        implementerRepository.findById(task.getImplementerId())
                                .defaultIfEmpty(new Implementer())
                                .map(implementer -> {
                                    AssignedTaskDTO dto = new AssignedTaskDTO();
                                    dto.setId(task.getId());
                                    dto.setTitle(task.getTitle());
                                    dto.setDescription(task.getDescription());
                                    dto.setAssignedAt(task.getAssignedAt());
                                    dto.setDeadline(task.getDeadline());
                                    dto.setTaskType(task.getTaskType());
                                    dto.setAccepted(task.isAccepted());
                                    dto.setClosed(task.isClosed());
                                    dto.setClosedByInitiator(task.isClosedByInitiator());
                                    dto.setInitiatorId(task.getInitiatorId());
                                    dto.setInitiatorName(initiator.getFullName());
                                    dto.setImplementerId(task.getImplementerId());
                                    dto.setImplementerName(implementer.getFullName());
                                    dto.setComment(task.getComment());
                                    dto.setUrgencyColor(computeUrgencyColor(task));
                                    return dto;
                                })
                );
    }

    public static String computeUrgencyColor(Task task) {
        if (task.isClosed()) return "done";
        if (task.isClosedByInitiator()) return "black";
        if (task.getDeadline() == null) return "black";

        LocalDate today = LocalDate.now();
        boolean overdue = task.getDeadline().isBefore(today);
        boolean oneDayLeft = task.getDeadline().equals(today.plusDays(1));

        if (!task.isAccepted()) {
            return overdue ? "blue" : "cyan";
        }
        if (overdue) return "red";
        if (oneDayLeft) return "yellow";
        return "green";
    }

    private Flux<Task> getClosedAssignedTasksForImplementer(int implementerId) {
        return taskRepository.findAllByImplementerId(implementerId)
                .filter(t -> "ASSIGNED".equals(t.getTaskType()))
                .filter(t -> t.isClosed() && !t.isClosedByInitiator());
    }
}
