package net.security.infosec.controllers.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.*;
import net.security.infosec.models.entity.Category;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.models.entity.Role;
import net.security.infosec.models.entity.Task;
import net.security.infosec.models.entity.Trouble;
import net.security.infosec.services.ImplementerService;
import net.security.infosec.services.OrgTreeCache;
import net.security.infosec.services.TaskService;
import net.security.infosec.services.TroubleTicketService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.Errors;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.result.view.Rendering;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/task")
public class TaskController {
    private final ImplementerService implementerService;
    private final TroubleTicketService troubleTicketService;
    private final TaskService taskService;
    private final OrgTreeCache orgTreeCache;
    @GetMapping()
    public Mono<Rendering> taskPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Task page")
                        .modelAttribute("index","task-page")
                        .build()
        );
    }

    @GetMapping("/info/week")
    @PreAuthorize("hasAnyRole('WORKER','MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> getInfo(@AuthenticationPrincipal Implementer implementer){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            ChartDTO chart = new ChartDTO();
            chart.setTitle(category.getName());
            chart.setCId(category.getId());
            chart.setStatus("неделю");
            chart.setDescription(category.getDescription());
            return implementerService.getUserById(implementer.getId()).flatMap(impl -> taskService.getImplementerTasksForWeek(impl).collectList().flatMap(tasks -> {
                int count = 0;
                for(Task task : tasks){
                        if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                        count++;
                    }
                }
                chart.setTaskCount(count);
                return Mono.just(chart);
            }));
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            CategoryDTO categoryDTO = new CategoryDTO();
            categoryDTO.setTitle(category.getName());
            return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                for(Trouble trouble : troubles){
                    TroubleDTO troubleDTO = new TroubleDTO();
                    troubleDTO.setTitle(trouble.getName());
                    troubleDTO.setId(trouble.getId());
                    categoryDTO.addTrouble(troubleDTO);
                }
                return taskService.getImplementerTasksForWeek(implementer).collectList().flatMap(tasks -> {
                    for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                        for(Task task : tasks){
                            if(task.getTroubleId() == troubleDTO.getId()){
                                TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                taskDTO.setTitle(task.getTitle());
                                taskDTO.setContent(task.getDescription());
                                taskDTO.setComment(task.getComment());
                                taskDTO.setTaskType(task.getTaskType());
                                taskDTO.setUsername(implementer.getFullName());
                                taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                troubleDTO.addTask(taskDTO);
                            }
                        }
                    }
                    categoryDTO.reconstruct();
                    categoryDTO.doSort();
                    return Mono.just(categoryDTO);
                });
            });
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","My task info")
                        .modelAttribute("index","task-info-page")
                        .modelAttribute("charts", chartFlux)
                        .modelAttribute("statistics",statistics)
                        .modelAttribute("taskList", taskService.getImplementerTasksForWeek(implementer))
                        .modelAttribute("dates", new DateDTO())
                        .build()
        );
        });
    }

    @GetMapping("/info/month")
    @PreAuthorize("hasAnyRole('WORKER','MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> getMonth(@AuthenticationPrincipal Implementer implementer){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            ChartDTO chart = new ChartDTO();
            chart.setTitle(category.getName());
            chart.setCId(category.getId());
            chart.setStatus("месяц");
            chart.setDescription(category.getDescription());
            return implementerService.getUserById(implementer.getId()).flatMap(impl -> taskService.getImplementerTasksForMonth(impl).collectList().flatMap(tasks -> {
                int count = 0;
                for(Task task : tasks){
                        if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                        count++;
                    }
                }
                chart.setTaskCount(count);
                return Mono.just(chart);
            }));
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            CategoryDTO categoryDTO = new CategoryDTO();
            categoryDTO.setTitle(category.getName());
            return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                for(Trouble trouble : troubles){
                    TroubleDTO troubleDTO = new TroubleDTO();
                    troubleDTO.setTitle(trouble.getName());
                    troubleDTO.setId(trouble.getId());
                    categoryDTO.addTrouble(troubleDTO);
                }
                return taskService.getImplementerTasksForMonth(implementer).collectList().flatMap(tasks -> {
                    for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                        for(Task task : tasks){
                            if(task.getTroubleId() == troubleDTO.getId()){
                                TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                taskDTO.setTitle(task.getTitle());
                                taskDTO.setContent(task.getDescription());
                                taskDTO.setComment(task.getComment());
                                taskDTO.setTaskType(task.getTaskType());
                                taskDTO.setUsername(implementer.getFullName());
                                taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                troubleDTO.addTask(taskDTO);
                            }
                        }
                    }
                    categoryDTO.reconstruct();
                    categoryDTO.doSort();
                    return Mono.just(categoryDTO);
                });
            });
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","My task info")
                        .modelAttribute("index","task-info-page")
                        .modelAttribute("charts", chartFlux)
                        .modelAttribute("statistics",statistics)
                        .modelAttribute("taskList", taskService.getImplementerTasksForMonth(implementer))
                        .modelAttribute("dates", new DateDTO())
                        .build()
        );
        });
    }

    @GetMapping("/info/year")
    @PreAuthorize("hasAnyRole('WORKER','MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> getYear(@AuthenticationPrincipal Implementer implementer){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            ChartDTO chart = new ChartDTO();
            chart.setTitle(category.getName());
            chart.setCId(category.getId());
            chart.setStatus("год");
            chart.setDescription(category.getDescription());
            return implementerService.getUserById(implementer.getId()).flatMap(impl -> taskService.getImplementerTasksForYear(impl).collectList().flatMap(tasks -> {
                int count = 0;
                for(Task task : tasks){
                        if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                        count++;
                    }
                }
                chart.setTaskCount(count);
                return Mono.just(chart);
            }));
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            CategoryDTO categoryDTO = new CategoryDTO();
            categoryDTO.setTitle(category.getName());
            return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                for(Trouble trouble : troubles){
                    TroubleDTO troubleDTO = new TroubleDTO();
                    troubleDTO.setTitle(trouble.getName());
                    troubleDTO.setId(trouble.getId());
                    categoryDTO.addTrouble(troubleDTO);
                }
                return taskService.getImplementerTasksForYear(implementer).collectList().flatMap(tasks -> {
                    for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                        for(Task task : tasks){
                            if(task.getTroubleId() == troubleDTO.getId()){
                                TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                taskDTO.setTitle(task.getTitle());
                                taskDTO.setContent(task.getDescription());
                                taskDTO.setComment(task.getComment());
                                taskDTO.setTaskType(task.getTaskType());
                                taskDTO.setUsername(implementer.getFullName());
                                taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                troubleDTO.addTask(taskDTO);
                            }
                        }
                    }
                    categoryDTO.reconstruct();
                    categoryDTO.doSort();
                    return Mono.just(categoryDTO);
                });
            });
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","My task info")
                        .modelAttribute("index","task-info-page")
                        .modelAttribute("charts", chartFlux)
                        .modelAttribute("statistics",statistics)
                        .modelAttribute("taskList", taskService.getImplementerTasksForYear(implementer))
                        .modelAttribute("dates", new DateDTO())
                        .build()
        );
        });
    }

    @PostMapping("/info/date")
    @PreAuthorize("hasAnyRole('WORKER','MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> getMainFromDate(@AuthenticationPrincipal Implementer implementer, @ModelAttribute(name = "dates") @Valid DateDTO dateDTO, Errors errors) {
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","My task info")
                            .modelAttribute("index","task-info-page")
                            .modelAttribute("charts", Flux.empty())
                            .modelAttribute("statistics", Flux.empty())
                            .modelAttribute("taskList", Flux.empty())
                            .modelAttribute("dates", dateDTO)
                            .build()
            );
        }
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            ChartDTO chart = new ChartDTO();
            chart.setTitle(category.getName());
            chart.setCId(category.getId());
            chart.setStatus("период с " + dateDTO.getBegin() + " по " + dateDTO.getEnd());
            chart.setDescription(category.getDescription());
            return implementerService.getUserById(implementer.getId()).flatMap(impl -> taskService.getImplementerTasksForDates(impl, dateDTO).collectList().flatMap(tasks -> {
                int count = 0;
                for (Task task : tasks) {
                        if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                        count++;
                    }
                }
                chart.setTaskCount(count);
                return Mono.just(chart);
            }));
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(implementer, category)).flatMap(category -> {
            CategoryDTO categoryDTO = new CategoryDTO();
            categoryDTO.setTitle(category.getName());
            return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                for (Trouble trouble : troubles) {
                    TroubleDTO troubleDTO = new TroubleDTO();
                    troubleDTO.setTitle(trouble.getName());
                    troubleDTO.setId(trouble.getId());
                    categoryDTO.addTrouble(troubleDTO);
                }
                return taskService.getImplementerTasksForDates(implementer, dateDTO).collectList().flatMap(tasks -> {
                    for (TroubleDTO troubleDTO : categoryDTO.getTroubles()) {
                        for (Task task : tasks) {
                            if (task.getTroubleId() == troubleDTO.getId()) {
                                TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                taskDTO.setTitle(task.getTitle());
                                taskDTO.setContent(task.getDescription());
                                taskDTO.setComment(task.getComment());
                                taskDTO.setTaskType(task.getTaskType());
                                taskDTO.setUsername(implementer.getFullName());
                                taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                troubleDTO.addTask(taskDTO);
                            }
                        }
                    }
                    categoryDTO.reconstruct();
                    categoryDTO.doSort();
                    return Mono.just(categoryDTO);
                });
            });
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","My task info")
                        .modelAttribute("index","task-info-page")
                        .modelAttribute("charts", chartFlux)
                        .modelAttribute("statistics",statistics)
                        .modelAttribute("taskList", taskService.getImplementerTasksForDates(implementer,dateDTO))
                        .modelAttribute("dates", dateDTO)
                        .build()
        );
        });
    }

    @GetMapping("/stat/week/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','MANAGER','MANAGER_ADN_KEP')")
    public Mono<Rendering> taskStatWeek(@PathVariable(name = "userId") int userId,
                                        @AuthenticationPrincipal Implementer currentUser){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        if(userId <= 0) {
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)){
                    ChartDTO chart = new ChartDTO();
                    chart.setTitle(category.getName());
                    chart.setCId(category.getId());
                    chart.setStatus("неделю");
                    chart.setDescription(category.getDescription());
                    return taskService.getWeek().collectList().flatMap(week -> {
                        int count = 0;
                        for (Task task : week) {
                                if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                                count++;
                            }
                        }
                        chart.setTaskCount(count);
                        return Mono.just(chart);
                    });
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    CategoryDTO categoryDTO = new CategoryDTO();
                    categoryDTO.setTitle(category.getName());
                    return implementerService.getAll().collectList().flatMap(implementers -> troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                        for (Trouble trouble : troubles) {
                            TroubleDTO troubleDTO = new TroubleDTO();
                            troubleDTO.setTitle(trouble.getName());
                            troubleDTO.setId(trouble.getId());
                            categoryDTO.addTrouble(troubleDTO);
                        }
                        return taskService.getWeek().collectList().flatMap(tasks -> {
                            for (TroubleDTO troubleDTO : categoryDTO.getTroubles()) {
                                for (Task task : tasks) {
                                    if (task.getTroubleId() == troubleDTO.getId()) {
                                        TaskDTO taskDTO = new TaskDTO();
                                        taskDTO.setId(task.getId());
                                        taskDTO.setTitle(task.getTitle());
                                        taskDTO.setContent(task.getDescription());
                                        taskDTO.setComment(task.getComment());
                                        taskDTO.setTaskType(task.getTaskType());
                                        taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                        troubleDTO.addTask(taskDTO);
                                        for (Implementer implementer : implementers) {
                                            if (task.getImplementerId() == implementer.getId()) {
                                                taskDTO.setUsername(implementer.getFullName());
                                            }
                                        }
                                    }
                                }
                            }
                            categoryDTO.reconstruct();
                            categoryDTO.doSort();
                            return Mono.just(categoryDTO);
                        });
                    }));
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "My task info")
                            .modelAttribute("index", "task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics", statistics)
                            .modelAttribute("taskList", taskService.getWeek())
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }else{
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                ChartDTO chart = new ChartDTO();
                chart.setTitle(category.getName());
                chart.setCId(category.getId());
                chart.setStatus("неделю");
                chart.setDescription(category.getDescription());
                return implementerService.getUserById(userId).flatMap(impl -> taskService.getImplementerTasksForWeek(impl).collectList().flatMap(tasks -> {
                    int count = 0;
                    for(Task task : tasks){
                            if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                            count++;
                        }
                    }
                    chart.setTaskCount(count);
                    return Mono.just(chart);
                }));
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                CategoryDTO categoryDTO = new CategoryDTO();
                categoryDTO.setTitle(category.getName());
                return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                    for(Trouble trouble : troubles){
                        TroubleDTO troubleDTO = new TroubleDTO();
                        troubleDTO.setTitle(trouble.getName());
                        troubleDTO.setId(trouble.getId());
                        categoryDTO.addTrouble(troubleDTO);
                    }
                    return implementerService.getUserById(userId).flatMap(implementer -> taskService.getImplementerTasksForWeek(implementer).collectList().flatMap(tasks -> {
                        for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                            for(Task task : tasks){
                                if(task.getTroubleId() == troubleDTO.getId()){
                                    TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                    taskDTO.setTitle(task.getTitle());
                                    taskDTO.setContent(task.getDescription());
                                    taskDTO.setUsername(implementer.getFullName());
                                    taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                    troubleDTO.addTask(taskDTO);
                                }
                            }
                        }
                        categoryDTO.reconstruct();
                        categoryDTO.doSort();
                        return Mono.just(categoryDTO);
                    }));
                });
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","My task info")
                            .modelAttribute("index","task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics",statistics)
                            .modelAttribute("taskList", implementerService.getUserById(userId).flatMapMany(implementer -> taskService.getImplementerTasksForWeek(implementer)))
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }
        });
    }

    @GetMapping("/stat/month/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','MANAGER','MANAGER_ADN_KEP')")
    public Mono<Rendering> taskStatMonth(@PathVariable(name = "userId") int userId,
                                         @AuthenticationPrincipal Implementer currentUser){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        if(userId <= 0) {
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    ChartDTO chart = new ChartDTO();
                    chart.setTitle(category.getName());
                    chart.setCId(category.getId());
                    chart.setStatus("месяц");
                    chart.setDescription(category.getDescription());
                    return taskService.getMonth().collectList().flatMap(month -> {
                        int count = 0;
                        for (Task task : month) {
                                if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                                count++;
                            }
                        }
                        chart.setTaskCount(count);
                        return Mono.just(chart);
                    });
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    CategoryDTO categoryDTO = new CategoryDTO();
                    categoryDTO.setTitle(category.getName());
                    return implementerService.getAll().collectList().flatMap(implementers -> troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                        for (Trouble trouble : troubles) {
                            TroubleDTO troubleDTO = new TroubleDTO();
                            troubleDTO.setTitle(trouble.getName());
                            troubleDTO.setId(trouble.getId());
                            categoryDTO.addTrouble(troubleDTO);
                        }
                        return taskService.getMonth().collectList().flatMap(tasks -> {
                            for (TroubleDTO troubleDTO : categoryDTO.getTroubles()) {
                                for (Task task : tasks) {
                                    if (task.getTroubleId() == troubleDTO.getId()) {
                                        TaskDTO taskDTO = new TaskDTO();
                                        taskDTO.setId(task.getId());
                                        taskDTO.setTitle(task.getTitle());
                                        taskDTO.setContent(task.getDescription());
                                        taskDTO.setComment(task.getComment());
                                        taskDTO.setTaskType(task.getTaskType());
                                        taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                        troubleDTO.addTask(taskDTO);
                                        for (Implementer implementer : implementers) {
                                            if (task.getImplementerId() == implementer.getId()) {
                                                taskDTO.setUsername(implementer.getFullName());
                                            }
                                        }
                                    }
                                }
                            }
                            categoryDTO.reconstruct();
                            categoryDTO.doSort();
                            return Mono.just(categoryDTO);
                        });
                    }));
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "My task info")
                            .modelAttribute("index", "task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics", statistics)
                            .modelAttribute("taskList", taskService.getMonth())
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }else{
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                ChartDTO chart = new ChartDTO();
                chart.setTitle(category.getName());
                chart.setCId(category.getId());
                chart.setStatus("месяц");
                chart.setDescription(category.getDescription());
                return implementerService.getUserById(userId).flatMap(impl -> taskService.getImplementerTasksForMonth(impl).collectList().flatMap(tasks -> {
                    int count = 0;
                    for(Task task : tasks){
                            if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                            count++;
                        }
                    }
                    chart.setTaskCount(count);
                    return Mono.just(chart);
                }));
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                CategoryDTO categoryDTO = new CategoryDTO();
                categoryDTO.setTitle(category.getName());
                return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                    for(Trouble trouble : troubles){
                        TroubleDTO troubleDTO = new TroubleDTO();
                        troubleDTO.setTitle(trouble.getName());
                        troubleDTO.setId(trouble.getId());
                        categoryDTO.addTrouble(troubleDTO);
                    }
                    return implementerService.getUserById(userId).flatMap(implementer -> taskService.getImplementerTasksForMonth(implementer).collectList().flatMap(tasks -> {
                        for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                            for(Task task : tasks){
                                if(task.getTroubleId() == troubleDTO.getId()){
                                    TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                    taskDTO.setTitle(task.getTitle());
                                    taskDTO.setContent(task.getDescription());
                                    taskDTO.setUsername(implementer.getFullName());
                                    taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                    troubleDTO.addTask(taskDTO);
                                }
                            }
                        }
                        categoryDTO.reconstruct();
                        categoryDTO.doSort();
                        return Mono.just(categoryDTO);
                    }));
                });
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","My task info")
                            .modelAttribute("index","task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics",statistics)
                            .modelAttribute("taskList", implementerService.getUserById(userId).flatMapMany(implementer -> taskService.getImplementerTasksForMonth(implementer)))
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }
        });
    }

    @GetMapping("/stat/year/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','MANAGER','MANAGER_ADN_KEP')")
    public Mono<Rendering> taskStatYear(@PathVariable(name = "userId") int userId,
                                        @AuthenticationPrincipal Implementer currentUser){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        if(userId <= 0) {
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    ChartDTO chart = new ChartDTO();
                    chart.setTitle(category.getName());
                    chart.setCId(category.getId());
                    chart.setStatus("год");
                    chart.setDescription(category.getDescription());
                    return taskService.getYear().collectList().flatMap(year -> {
                        int count = 0;
                        for (Task task : year) {
                                if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                                count++;
                            }
                        }
                        chart.setTaskCount(count);
                        return Mono.just(chart);
                    });
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    CategoryDTO categoryDTO = new CategoryDTO();
                    categoryDTO.setTitle(category.getName());
                    return implementerService.getAll().collectList().flatMap(implementers -> troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                        for (Trouble trouble : troubles) {
                            TroubleDTO troubleDTO = new TroubleDTO();
                            troubleDTO.setTitle(trouble.getName());
                            troubleDTO.setId(trouble.getId());
                            categoryDTO.addTrouble(troubleDTO);
                        }
                        return taskService.getYear().collectList().flatMap(tasks -> {
                            for (TroubleDTO troubleDTO : categoryDTO.getTroubles()) {
                                for (Task task : tasks) {
                                    if (task.getTroubleId() == troubleDTO.getId()) {
                                        TaskDTO taskDTO = new TaskDTO();
                                        taskDTO.setId(task.getId());
                                        taskDTO.setTitle(task.getTitle());
                                        taskDTO.setContent(task.getDescription());
                                        taskDTO.setComment(task.getComment());
                                        taskDTO.setTaskType(task.getTaskType());
                                        taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                        troubleDTO.addTask(taskDTO);
                                        for (Implementer implementer : implementers) {
                                            if (task.getImplementerId() == implementer.getId()) {
                                                taskDTO.setUsername(implementer.getFullName());
                                            }
                                        }
                                    }
                                }
                            }
                            categoryDTO.reconstruct();
                            categoryDTO.doSort();
                            return Mono.just(categoryDTO);
                        });
                    }));
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "My task info")
                            .modelAttribute("index", "task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics", statistics)
                            .modelAttribute("taskList", taskService.getYear())
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }else{
            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                ChartDTO chart = new ChartDTO();
                chart.setTitle(category.getName());
                chart.setCId(category.getId());
                chart.setStatus("год");
                chart.setDescription(category.getDescription());
                return implementerService.getUserById(userId).flatMap(impl -> taskService.getImplementerTasksForYear(impl).collectList().flatMap(tasks -> {
                    int count = 0;
                    for(Task task : tasks){
                            if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                            count++;
                        }
                    }
                    chart.setTaskCount(count);
                    return Mono.just(chart);
                }));
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                CategoryDTO categoryDTO = new CategoryDTO();
                categoryDTO.setTitle(category.getName());
                return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                    for(Trouble trouble : troubles){
                        TroubleDTO troubleDTO = new TroubleDTO();
                        troubleDTO.setTitle(trouble.getName());
                        troubleDTO.setId(trouble.getId());
                        categoryDTO.addTrouble(troubleDTO);
                    }
                    return implementerService.getUserById(userId).flatMap(implementer -> taskService.getImplementerTasksForYear(implementer).collectList().flatMap(tasks -> {
                        for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                            for(Task task : tasks){
                                if(task.getTroubleId() == troubleDTO.getId()){
                                    TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                    taskDTO.setTitle(task.getTitle());
                                    taskDTO.setContent(task.getDescription());
                                    taskDTO.setUsername(implementer.getFullName());
                                    taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                    troubleDTO.addTask(taskDTO);
                                }
                            }
                        }
                        categoryDTO.reconstruct();
                        categoryDTO.doSort();
                        return Mono.just(categoryDTO);
                    }));
                });
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","My task info")
                            .modelAttribute("index","task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics",statistics)
                            .modelAttribute("taskList", implementerService.getUserById(userId).flatMapMany(implementer -> taskService.getImplementerTasksForYear(implementer)))
                            .modelAttribute("dates", new DateDTO())
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }
        });
    }

    @PostMapping("/stat/date/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN','DIRECTOR','MANAGER','MANAGER_ADN_KEP')")
    public Mono<Rendering> viewStatFromDate(@PathVariable(name = "userId") int userId, @ModelAttribute(name = "dates") @Valid DateDTO dateDTO, Errors errors,
                                            @AuthenticationPrincipal Implementer currentUser){
        return troubleTicketService.getTroubleCategoryMap().flatMap(troubleCategoryMap -> {
        if(userId <= 0) {

            if(errors.hasErrors()){
                return Mono.just(
                        Rendering.view("template")
                                .modelAttribute("title", "My task info")
                                .modelAttribute("index", "task-stat-page")
                                .modelAttribute("charts", Flux.empty())
                                .modelAttribute("statistics", Flux.empty())
                                .modelAttribute("taskList", Flux.empty())
                                .modelAttribute("dates", dateDTO)
                                .modelAttribute("users", visibleUsers(currentUser))
                                .modelAttribute("orgUnits", visibleUnits(currentUser))
                                .modelAttribute("userId",userId)
                                .build()
                );
            }

            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    ChartDTO chart = new ChartDTO();
                    chart.setTitle(category.getName());
                    chart.setCId(category.getId());
                    chart.setStatus("период с " + dateDTO.getBegin() + " по " + dateDTO.getEnd());
                    chart.setDescription(category.getDescription());
                    return taskService.getFromDate(dateDTO).collectList().flatMap(dateTasks -> {
                        int count = 0;
                        for (Task task : dateTasks) {
                                if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                                count++;
                            }
                        }
                        chart.setTaskCount(count);
                        return Mono.just(chart);
                    });
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().flatMap(category -> {
                if(canViewCategory(currentUser, category)) {
                    CategoryDTO categoryDTO = new CategoryDTO();
                    categoryDTO.setTitle(category.getName());
                    return implementerService.getAll().collectList().flatMap(implementers -> troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                        for (Trouble trouble : troubles) {
                            TroubleDTO troubleDTO = new TroubleDTO();
                            troubleDTO.setTitle(trouble.getName());
                            troubleDTO.setId(trouble.getId());
                            categoryDTO.addTrouble(troubleDTO);
                        }
                        return taskService.getFromDate(dateDTO).collectList().flatMap(tasks -> {
                            for (TroubleDTO troubleDTO : categoryDTO.getTroubles()) {
                                for (Task task : tasks) {
                                    if (task.getTroubleId() == troubleDTO.getId()) {
                                        TaskDTO taskDTO = new TaskDTO();
                                        taskDTO.setId(task.getId());
                                        taskDTO.setTitle(task.getTitle());
                                        taskDTO.setContent(task.getDescription());
                                        taskDTO.setComment(task.getComment());
                                        taskDTO.setTaskType(task.getTaskType());
                                        taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                        troubleDTO.addTask(taskDTO);
                                        for (Implementer implementer : implementers) {
                                            if (task.getImplementerId() == implementer.getId()) {
                                                taskDTO.setUsername(implementer.getFullName());
                                            }
                                        }
                                    }
                                }
                            }
                            categoryDTO.reconstruct();
                            categoryDTO.doSort();
                            return Mono.just(categoryDTO);
                        });
                    }));
                }else{
                    return Mono.empty();
                }
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "My task info")
                            .modelAttribute("index", "task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics", statistics)
                            .modelAttribute("taskList", taskService.getFromDate(dateDTO))
                            .modelAttribute("dates", dateDTO)
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }else{

            if(errors.hasErrors()){
                return Mono.just(
                        Rendering.view("template")
                                .modelAttribute("title","My task info")
                                .modelAttribute("index","task-stat-page")
                                .modelAttribute("charts", Flux.empty())
                                .modelAttribute("statistics",Flux.empty())
                                .modelAttribute("taskList", Flux.empty())
                                .modelAttribute("dates", dateDTO)
                                .modelAttribute("users", visibleUsers(currentUser))
                                .modelAttribute("orgUnits", visibleUnits(currentUser))
                                .modelAttribute("userId",userId)
                                .build()
                );
            }

            Flux<ChartDTO> chartFlux = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                ChartDTO chart = new ChartDTO();
                chart.setTitle(category.getName());
                chart.setCId(category.getId());
                chart.setStatus("за период с " + dateDTO.getBegin() + " по " + dateDTO.getEnd());
                chart.setDescription(category.getDescription());
                return implementerService.getUserById(userId).flatMap(impl -> taskService.getImplementerTasksForDates(impl,dateDTO).collectList().flatMap(tasks -> {
                    int count = 0;
                    for(Task task : tasks){
                            if(troubleCategoryMap.containsKey(task.getTroubleId()) && troubleCategoryMap.get(task.getTroubleId()) == category.getId()){
                            count++;
                        }
                    }
                    chart.setTaskCount(count);
                    return Mono.just(chart);
                }));
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(ChartDTO::getCId)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            Flux<CategoryDTO> statistics = troubleTicketService.getAllCategories().filter(category -> canViewCategory(currentUser, category)).flatMap(category -> {
                CategoryDTO categoryDTO = new CategoryDTO();
                categoryDTO.setTitle(category.getName());
                return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(troubles -> {
                    for(Trouble trouble : troubles){
                        TroubleDTO troubleDTO = new TroubleDTO();
                        troubleDTO.setTitle(trouble.getName());
                        troubleDTO.setId(trouble.getId());
                        categoryDTO.addTrouble(troubleDTO);
                    }
                    return implementerService.getUserById(userId).flatMap(implementer -> taskService.getImplementerTasksForDates(implementer,dateDTO).collectList().flatMap(tasks -> {
                        for(TroubleDTO troubleDTO : categoryDTO.getTroubles()){
                            for(Task task : tasks){
                                if(task.getTroubleId() == troubleDTO.getId()){
                                    TaskDTO taskDTO = new TaskDTO();
                                    taskDTO.setId(task.getId());
                                    taskDTO.setTitle(task.getTitle());
                                    taskDTO.setContent(task.getDescription());
                                    taskDTO.setUsername(implementer.getFullName());
                                    taskDTO.setPlacedAt(task.getExecuteDate());
                                taskDTO.setStartTime(task.getStartTime());
                                taskDTO.setEndTime(task.getEndTime());
                                    troubleDTO.addTask(taskDTO);
                                }
                            }
                        }
                        categoryDTO.reconstruct();
                        categoryDTO.doSort();
                        return Mono.just(categoryDTO);
                    }));
                });
            }).collectList().flatMapMany(l -> {
                l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
                return Flux.fromIterable(l);
            }).flatMapSequential(Mono::just);

            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","My task info")
                            .modelAttribute("index","task-stat-page")
                            .modelAttribute("charts", chartFlux)
                            .modelAttribute("statistics",statistics)
                            .modelAttribute("taskList", implementerService.getUserById(userId).flatMapMany(implementer -> taskService.getImplementerTasksForDates(implementer, dateDTO)))
                            .modelAttribute("dates", dateDTO)
                            .modelAttribute("users", visibleUsers(currentUser))
                            .modelAttribute("orgUnits", visibleUnits(currentUser))
                            .modelAttribute("userId",userId)
                            .build()
            );
        }
        });
    }

    @GetMapping("/new/reg")
    public Mono<Rendering> taskReg(@AuthenticationPrincipal Implementer user){
        if(user.getRole() == Role.ADMIN){
            return Mono.just(adminTaskStub("Закрытие заявки"));
        }
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Task completed page")
                        .modelAttribute("index","task-completed-page")
                        .modelAttribute("troubleTickets", troubleTicketService.getTroubleTickets(user))
                        .modelAttribute("task", new TaskDataTransferObject())
                        .build()
        );
    }

    @PostMapping("/new/add")
    public Mono<Rendering> taskAdd(@AuthenticationPrincipal Implementer implementer, @ModelAttribute(name = "task") @Valid TaskDataTransferObject task, Errors errors){
        if(implementer.getRole() == Role.ADMIN){
            return Mono.just(adminTaskStub("Закрытие заявки"));
        }
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Task completed page")
                            .modelAttribute("index","task-completed-page")
                            .modelAttribute("troubleTickets", troubleTicketService.getTroubleTickets(implementer))
                            .modelAttribute("task", task)
                            .build()
            );
        }

        task.setImplementerId(implementer.getId());

        return taskService.saveTask(task).flatMap(t -> {
            log.info("task saved: " + t.toString());
            return implementerService.updateImplementerTask(implementer, t);
        }).flatMap(i -> {
            log.info("Implementer updated: " + i.toString());
            return Mono.just(Rendering.redirectTo("/").build());
        });
    }

    @GetMapping("/{tid}/edit")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> taskEditPage(@PathVariable int tid,
                                        @AuthenticationPrincipal Implementer user){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Task edit page")
                        .modelAttribute("index","task-edit-page")
                        .modelAttribute("task",
                                taskService.getTaskDTO(tid).flatMap(taskDTO -> troubleTicketService.getTroubleById(taskDTO.getTroubleId()).flatMap(trouble -> {
                                    TroubleDTO troubleDTO = new TroubleDTO(trouble);
                                    taskDTO.setTroubleId(trouble.getId());
                                    taskDTO.setTrouble(troubleDTO);
                                    return troubleTicketService.getCategoryById(trouble.getCategoryId()).flatMap(category -> {
                                        CategoryDTO categoryDTO = new CategoryDTO(category);
                                        taskDTO.setCategoryId(category.getId());
                                        taskDTO.setCategory(categoryDTO);
                                        return Mono.just(taskDTO);
                                    });
                                }))
                        )
                        .modelAttribute("implementers", visibleUsers(user))
                        .modelAttribute("categories", troubleTicketService.getAllCategories()
                                .filter(category -> orgTreeCache.canViewContent(user, category.getOrgUnitId())))
                        .modelAttribute("troubles", troubleTicketService.getAllTrouble()
                                .filter(trouble -> orgTreeCache.canViewContent(user, trouble.getOrgUnitId())))
                        .modelAttribute("workDayEnd",
                                taskService.getTaskById(tid)
                                        .flatMap(task -> implementerService.getUserById(task.getImplementerId()))
                                        .map(impl -> impl.getWorkDayEnd() != null ? impl.getWorkDayEnd().toString() : "18:00")
                                        .defaultIfEmpty("18:00")
                        )
                        .build()
        );
    }

    @PostMapping("/edit")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','MANAGER_ADN_KEP')")
    public Mono<Rendering> taskUpdate(@ModelAttribute(name = "task") @Valid TaskDTO taskDTO, Errors errors,
                                      @AuthenticationPrincipal Implementer user){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Task edit page")
                            .modelAttribute("index","task-edit-page")
                            .modelAttribute("task", taskDTO)
                            .modelAttribute("implementers", visibleUsers(user))
                            .modelAttribute("categories", troubleTicketService.getAllCategories()
                                    .filter(category -> orgTreeCache.canViewContent(user, category.getOrgUnitId())))
                            .modelAttribute("troubles", troubleTicketService.getAllTrouble()
                                    .filter(trouble -> orgTreeCache.canViewContent(user, trouble.getOrgUnitId())))
                            .build()
            );
        }

        return taskService.getTaskById(taskDTO.getId()).flatMap(originalTask -> taskService.updateTask(taskDTO).flatMap(task -> implementerService.removeTaskFromImplementer(originalTask).flatMap(implementer -> implementerService.addTaskInImplementer(task).flatMap(impl -> {
            log.info("SAVED!");
            return Mono.just(Rendering.redirectTo("/").build());
        }))));
    }

    @GetMapping("/kpi")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> kpiPage(@AuthenticationPrincipal Implementer user){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","KPI — Загруженность")
                        .modelAttribute("index","kpi-page")
                        .modelAttribute("orgUnits", visibleUnits(user))
                        .modelAttribute("currentUser", user)
                        .build()
        );
    }

    @GetMapping("/systems")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<Rendering> reportSystemsPage() {
        return Mono.just(
            Rendering.view("template")
                .modelAttribute("title", "Информационные системы")
                .modelAttribute("index", "report-systems-page")
                .build()
        );
    }

    // ==================== ASSIGNED TASKS PAGES ====================

    @GetMapping("/assign")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> assignPage(@AuthenticationPrincipal Implementer user) {
        if(user.getRole() == Role.ADMIN){
            return Mono.just(adminTaskStub("Назначение задачи"));
        }
        return troubleTicketService.getAllCategories()
                .filter(category -> orgTreeCache.canViewContent(user, category.getOrgUnitId()))
                .collectList().flatMap(categories -> {
            List<CategoryDTO> cats = categories.stream()
                    .map(CategoryDTO::new)
                    .collect(Collectors.toList());
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "Назначить задачу")
                            .modelAttribute("index", "task-assign-page")
                            .modelAttribute("categories", cats)
                            .modelAttribute("currentUser", user)
                            .build()
            );
        });
    }

    @GetMapping("/assign/new")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP','ADMIN')")
    public Mono<Rendering> assignNewPage(@AuthenticationPrincipal Implementer user) {
        if(user.getRole() == Role.ADMIN){
            return Mono.just(adminTaskStub("Назначение задачи"));
        }
        return troubleTicketService.getAllCategories()
                .filter(category -> orgTreeCache.canViewContent(user, category.getOrgUnitId()))
                .collectList().flatMap(categories -> {
            List<CategoryDTO> cats = categories.stream()
                    .map(CategoryDTO::new)
                    .collect(Collectors.toList());
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "Новая задача")
                            .modelAttribute("index", "task-assign-form")
                            .modelAttribute("categories", cats)
                            .build()
            );
        });
    }

    @GetMapping("/assigned")
    public Mono<Rendering> assignedPage(@AuthenticationPrincipal Implementer user) {
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title", "Назначенные задачи")
                        .modelAttribute("index", "task-assigned-page")
                        .modelAttribute("currentUser", user)
                        .build()
        );
    }

    @GetMapping("/{id}")
    public Mono<Rendering> taskDetailPage(@PathVariable int id,
                                           @AuthenticationPrincipal Implementer user) {
        return taskService.getTaskDetail(id).flatMap(task -> {
            boolean isInitiator = task.getInitiatorId() == user.getId();
            boolean isAssignee = task.getImplementerId() == user.getId() && !task.isClosed();
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title", "Задача: " + task.getTitle())
                            .modelAttribute("index", "task-detail-page")
                            .modelAttribute("task", task)
                            .modelAttribute("isInitiator", isInitiator)
                            .modelAttribute("isAssignee", isAssignee)
                            .modelAttribute("currentUser", user)
                            .build()
            );
        });
    }

    private boolean canViewCategory(Implementer user, Category category) {
        return orgTreeCache.canViewContent(user, category.getOrgUnitId());
    }

    private Rendering adminTaskStub(String title) {
        return Rendering.view("template")
                .modelAttribute("title", title)
                .modelAttribute("index", "task-admin-stub")
                .build();
    }

    private Flux<Implementer> visibleUsers(Implementer user) {
        return implementerService.getAll().filter(i -> orgTreeCache.canViewPeople(user, i.getOrgUnitId()));
    }

    private List<OrgUnit> visibleUnits(Implementer user) {
        OrgScope scope = orgTreeCache.scopeFor(user);
        if (scope.allContent()) {
            return orgTreeCache.all().values().stream()
                    .sorted(Comparator.comparing(OrgUnit::getPath))
                    .toList();
        }
        return scope.contentUnits().stream()
                .map(orgTreeCache::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(OrgUnit::getPath))
                .toList();
    }
}
