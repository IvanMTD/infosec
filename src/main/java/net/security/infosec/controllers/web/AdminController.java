package net.security.infosec.controllers.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.CategoryDTO;
import net.security.infosec.models.dto.ImplementerDataTransferObject;
import net.security.infosec.models.dto.TicketDataTransferObject;
import net.security.infosec.models.dto.TroubleDTO;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import net.security.infosec.models.entity.Trouble;
import net.security.infosec.services.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.Errors;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/admin")
public class AdminController {
    private final ImplementerService implementerService;
    private final TroubleTicketService troubleTicketService;
    private final DepartmentService departmentService;
    private final DivisionService divisionService;
    private final EmployeeService employeeService;
    private final OrgUnitService orgUnitService;
    private final OrgTreeCache orgTreeCache;
    private final AccountMergeAuditService accountMergeAuditService;

    @GetMapping()
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> adminPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Admin page")
                        .modelAttribute("index","admin-page")
                        .build()
        );
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> usersPage(@AuthenticationPrincipal Implementer currentUser){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Users page")
                        .modelAttribute("index","users-page")
                        .modelAttribute("users", implementerService.getAll())
                        .modelAttribute("currentUserId", currentUser.getId())
                        .modelAttribute("implementer", new ImplementerDataTransferObject())
                        .modelAttribute("roles",Role.values())
                        .modelAttribute("departmentRoles", DepartmentRole.values())
                        .modelAttribute("orgUnitList", orgUnitService.findAll())
                        .modelAttribute("mergeAudits", accountMergeAuditService.unresolved().collectList())
                        .modelAttribute("mergeAuditHistory", accountMergeAuditService.history().collectList())
                        .build()
        );
    }

    /*@GetMapping("/user/reg")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> userReg(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","User registration")
                        .modelAttribute("index","user-reg-page")
                        .modelAttribute("roles", Role.values())
                        .modelAttribute("implementer", new ImplementerDataTransferObject())
                        .build()
        );
    }*/

    @PostMapping("/user/add")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> userAdd(@ModelAttribute(name = "implementer") @Valid ImplementerDataTransferObject implementer, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Users page")
                            .modelAttribute("index","users-page")
                            .modelAttribute("users", implementerService.getAll())
                            .modelAttribute("implementer", implementer)
                            .modelAttribute("roles",Role.values())
                            .modelAttribute("orgUnitList", orgUnitService.findAll())
                            .build()
            );
        }

        return implementerService.saveImplementer(implementer).flatMap(impl -> {
            log.info("user saved: " + impl.toString());
            return Mono.just(Rendering.redirectTo("/admin/users").build());
        });
    }

    @GetMapping("/user/edit")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> userEdit(@RequestParam(name = "id") int id){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","User edit page")
                        .modelAttribute("index","user-edit-page")
                        .modelAttribute("implementer", implementerService.getUserDtoById(id))
                        .modelAttribute("roles", Role.values())
                        .modelAttribute("departments", DepartmentRole.values())
                        .modelAttribute("orgUnitList", orgUnitService.findAll())
                        .build()
        );
    }

    @PostMapping("/user/update")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> userUpdate(@ModelAttribute(name = "implementer") @Valid ImplementerDataTransferObject implementerDTO, Errors errors){
        if(errors.hasFieldErrors("firstname") || errors.hasFieldErrors("middleName") || errors.hasFieldErrors("lastname") || errors.hasFieldErrors("officePosition")){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","User edit page")
                            .modelAttribute("index","user-edit-page")
                            .modelAttribute("implementer", implementerDTO)
                            .modelAttribute("roles", Role.values())
                            .modelAttribute("departments", DepartmentRole.values())
                            .modelAttribute("orgUnitList", orgUnitService.findAll())
                            .build()
            );
        }
        return implementerService.updateImplementer(implementerDTO).flatMap(implementer -> {
            log.info("implementer updated: " + implementer.toString());
            return Mono.just(Rendering.redirectTo("/admin/users").build());
        });
    }

    @GetMapping("/user/merge-audit/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> resolveMergeAudit(@RequestParam(name = "id") long id) {
        return accountMergeAuditService.resolve(id)
                .then(Mono.just(Rendering.redirectTo("/admin/users").build()));
    }

    @PostMapping("/user/toggle-block")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> userToggleBlock(ServerWebExchange exchange, @AuthenticationPrincipal Implementer currentUser){
        return exchange.getFormData().flatMap(form -> {
            int id = Integer.parseInt(form.getFirst("id"));
            boolean enabled = Boolean.parseBoolean(form.getFirst("enabled"));
            if (id == currentUser.getId()) {
                return Mono.just(Rendering.redirectTo("/admin/users").build());
            }
            return implementerService.setEnabled(id, enabled)
                    .doOnNext(user -> log.info("Пользователь {} {}", user.getEmail(), enabled ? "разблокирован" : "заблокирован"))
                    .then(Mono.just(Rendering.redirectTo("/admin/users").build()));
        });
    }

    // При удалении исполнителя нужно решить, удалять ли все задания выполненные этим исполнителем. Так что вопрос пока открытый.
    /*@GetMapping("/user/delete")
    public Mono<Rendering> userDelete(@RequestParam(name = "select") int id){
        return implementerService.deleteImplementerById(id).then(Mono.just(Rendering.redirectTo("/admin/users").build()));
    }*/

    @GetMapping("/works")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> worksPage(){

        Flux<CategoryDTO> categoryFlux = troubleTicketService.getAllCategories().flatMap(category -> {
            CategoryDTO categoryDTO = new CategoryDTO();
            categoryDTO.setId(category.getId());
            categoryDTO.setTitle(category.getName());
            categoryDTO.setDescription(category.getDescription());
            categoryDTO.setOrgUnitId(category.getOrgUnitId());
            return troubleTicketService.getTroublesByCategoryId(category.getId()).collectList().flatMap(tl -> {
                List<TroubleDTO> troubleDTOList = new ArrayList<>();
                for(Trouble trouble : tl){
                    TroubleDTO troubleDTO = new TroubleDTO();
                    troubleDTO.setId(trouble.getId());
                    troubleDTO.setTitle(trouble.getName());
                    troubleDTO.setDescription(trouble.getDescription());
                    troubleDTO.setOrgUnitId(trouble.getOrgUnitId());
                    troubleDTOList.add(troubleDTO);
                }
                categoryDTO.setTroubles(troubleDTOList);
                return Mono.just(categoryDTO);
            });
        }).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(CategoryDTO::getTitle)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);

        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Works page")
                        .modelAttribute("index","works-page")
                        .modelAttribute("categories", categoryFlux)
                        .modelAttribute("ticket", new TicketDataTransferObject())
                        .modelAttribute("categories2", troubleTicketService.getAllCategories())
                        .modelAttribute("orgUnits", orgUnitService.findAll())
                        .modelAttribute("unitTitles", orgTreeCache.titles())
                        .build()
        );
    }

    @GetMapping("/settings")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> settingsPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Настройки")
                        .modelAttribute("index","admin-settings-page")
                        .build()
        );
    }

    @GetMapping("/departments")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> departmentSettings(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Structures")
                        .modelAttribute("index","structures-page")
                        .modelAttribute("departmentList", departmentService.getAll())
                        .build()
        );
    }

    @GetMapping("/divisions")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> divisionSettings(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Division")
                        .modelAttribute("index","divisions-page")
                        .modelAttribute("divisionList", divisionService.getAll())
                        .build()
        );
    }

    @GetMapping("/employees")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> employeeSettings(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Employees")
                        .modelAttribute("index", "employees-page")
                        .modelAttribute("employeeList", employeeService.getAll())
                        .build()
        );
    }

    @GetMapping("/categories")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> categoriesPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Categories page")
                        .modelAttribute("index", "categories-page")
                        .modelAttribute("categories", troubleTicketService.getAllCategories())
                        .build()
        );
    }

    @GetMapping("/category/reg")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> categoryReg(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Category registration")
                        .modelAttribute("index","category-reg-page")
                        .modelAttribute("ticket", new TicketDataTransferObject())
                        .modelAttribute("orgUnits", orgUnitService.findAll())
                        .build()
        );
    }

    @PostMapping("/category/add")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> categoryAdd(@ModelAttribute(name = "ticket") @Valid TicketDataTransferObject ticket, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Category registration")
                            .modelAttribute("index","category-reg-page")
                            .modelAttribute("ticket", ticket)
                            .modelAttribute("orgUnits", orgUnitService.findAll())
                            .build()
            );
        }
        return troubleTicketService.saveCategory(ticket).flatMap(category -> {
            log.info("Category saved: " + category.toString());
            return Mono.just(Rendering.redirectTo("/admin/works").build());
        });
    }

    @GetMapping("/category/edit/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> categoryEdit(@PathVariable(name = "id") int id){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Category edit page")
                        .modelAttribute("index","category-edit-page")
                        .modelAttribute("orgUnits", orgUnitService.findAll())
                        .modelAttribute("ticket", troubleTicketService.getCategoryDTOById(id))
                        .build()
        );
    }

    @PostMapping("/category/update/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> categoryUpdate(@ModelAttribute(name = "ticket") @Valid TicketDataTransferObject ticketDTO, Errors errors, @PathVariable(name = "id") int id){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Category edit page")
                            .modelAttribute("index","category-edit-page")
                            .modelAttribute("orgUnits", orgUnitService.findAll())
                            .modelAttribute("ticket", ticketDTO)
                            .build()
            );
        }
        return troubleTicketService.updateCategory(ticketDTO,id).flatMap(category -> {
            log.info("category updated: " + category.toString());
            return Mono.just(Rendering.redirectTo("/admin/works").build());
        });
    }

    @GetMapping("/troubles")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> troublesPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Troubles page")
                        .modelAttribute("index","troubles-page")
                        .modelAttribute("categories", troubleTicketService.getAllCategories())
                        .modelAttribute("troubles", troubleTicketService.getAllTrouble())
                        .build()
        );
    }

    @GetMapping("/trouble/reg")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> troubleReg(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Trouble registration")
                        .modelAttribute("index","trouble-reg-page")
                        .modelAttribute("categories", troubleTicketService.getAllCategories())
                        .modelAttribute("ticket", new TicketDataTransferObject())
                        .build()
        );
    }

    @PostMapping("/trouble/add")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> troubleAdd(@ModelAttribute(name = "ticket") @Valid TicketDataTransferObject ticket, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Trouble registration")
                            .modelAttribute("index","trouble-reg-page")
                            .modelAttribute("categories", troubleTicketService.getAllCategories())
                            .modelAttribute("ticket", ticket)
                            .build()
            );
        }
        return troubleTicketService.saveTroubleInCategory(ticket).flatMap(category -> {
            log.info("Trouble added to category " + category.getName() + " and now: " + category);
            return Mono.just(Rendering.redirectTo("/admin/works").build());
        });
    }

    @GetMapping("/trouble/edit/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> troubleEdit(@PathVariable(name = "id") int id){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Trouble edit page")
                        .modelAttribute("index","trouble-edit-page")
                        .modelAttribute("categories", troubleTicketService.getAllCategories())
                        .modelAttribute("ticket", troubleTicketService.getTroubleDTOById(id))
                        .build()
        );
    }

    @PostMapping("/trouble/update/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> troubleUpdate(@ModelAttribute(name = "ticket") @Valid TicketDataTransferObject ticketDTO, Errors errors, @PathVariable(name = "id") int id){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Trouble edit page")
                            .modelAttribute("index","trouble-edit-page")
                            .modelAttribute("categories", troubleTicketService.getAllCategories())
                            .modelAttribute("ticket", ticketDTO)
                            .build()
            );
        }

        return troubleTicketService.updateTrouble(ticketDTO,id).flatMap(trouble -> {
            log.info("saved " + trouble.toString());
            return troubleTicketService.redirectTroubleInCategory(trouble).flatMap(category -> {
                log.info("redirect trouble in category");
                return Mono.just(Rendering.redirectTo("/admin/works").build());
            });
        });
    }

    @GetMapping("/systems")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<Rendering> systemsPage() {
        return Mono.just(
            Rendering.view("template")
                .modelAttribute("title", "Системы")
                .modelAttribute("index", "systems-page")
                .build()
        );
    }

    @GetMapping("/ticker")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> tickerPage() {
        return Mono.just(
            Rendering.view("template")
                .modelAttribute("title", "Лента безопасности")
                .modelAttribute("index", "ticker-page")
                .build()
        );
    }
}
