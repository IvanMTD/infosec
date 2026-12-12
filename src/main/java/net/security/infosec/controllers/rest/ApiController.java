package net.security.infosec.controllers.rest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.*;
import net.security.infosec.models.entity.*;
import net.security.infosec.services.AppSettingsService;
import net.security.infosec.services.DepartmentService;
import net.security.infosec.services.DivisionService;
import net.security.infosec.services.DynamicLdapTemplate;
import net.security.infosec.services.EmployeeService;
import net.security.infosec.services.ExcelReportService;
import net.security.infosec.services.ImplementerService;
import net.security.infosec.services.JobSystemService;
import net.security.infosec.services.LdapSyncService;
import net.security.infosec.services.OrgTreeCache;
import net.security.infosec.services.RssService;
import net.security.infosec.services.TaskService;
import net.security.infosec.services.TroubleTicketService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.LocalDate;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApiController {

    private final EmployeeService employeeService;
    private final DepartmentService departmentService;
    private final DivisionService divisionService;
    private final ExcelReportService excelReportService;
    private final JobSystemService jobSystemService;
    private final LdapSyncService ldapSyncService;
    private final OrgTreeCache orgTreeCache;
    private final AppSettingsService appSettingsService;
    private final DynamicLdapTemplate dynamicLdap;
    private final TroubleTicketService troubleTicketService;
    private final TaskService taskService;
    private final ImplementerService implementerService;
    private final RssService rssService;

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/add/employee")
    public Mono<EmployeeDTO> addEmployee(@RequestBody PersonDTO personDTO){
        log.info("controller request on \"/api/add/employee\" with data [{}]",personDTO);
        return employeeService.setup(personDTO).flatMap(saved -> {
            log.info("data saved [{}]",saved);
            return Mono.just(new EmployeeDTO(saved));
        });
    }

    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("OK");
    }

    @GetMapping("/search/free/employees")
    public Flux<EmployeeDTO> searchFreeEmployees(@RequestParam(name = "query") String query){
        return employeeService.searchFreeEmployees(query).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getFullName)).collect(Collectors.toList());
            if(l.size() > 10){
                return Flux.fromIterable(l).take(10);
            }else{
                return Flux.fromIterable(l);
            }
        }).flatMapSequential(employee -> Mono.just(new EmployeeDTO(employee)));
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @GetMapping("/pinout/employee")
    public Mono<EmployeeDTO> pinOut(@RequestParam(name = "employeeId") long id){
        return employeeService.pinOut(id).flatMap(employee -> {
            log.info("employee pin out [{}]",employee);
            return Mono.just(new EmployeeDTO(employee));
        });
    }

    @GetMapping("/search/employees")
    public Flux<EmployeeDTO> searchEmployees(@RequestParam(name = "search") String search){
        return employeeService.findBySearchData(search).flatMap(employee -> {
           if(employee.getDepartmentId() == 0 && employee.getDivisionId() == 0){
               return Mono.empty();
           }else{
               return Mono.just(new EmployeeDTO(employee));
           }
        });
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @GetMapping("/auth/employee/update")
    public Mono<EmployeeDTO> updateEmployee(@ModelAttribute(name = "employee") EmployeeDTO employeeDTO){
        return employeeService.getBy(employeeDTO.getId()).flatMap(employee -> {
            employee.setNumber(employeeDTO.getNumber());
            employee.setLastname(employeeDTO.getLastname());
            employee.setName(employeeDTO.getName());
            employee.setMiddleName(employeeDTO.getMiddleName());
            employee.setAddress(employeeDTO.getAddress());
            employee.setCabinet(employeeDTO.getCabinet());
            employee.setPhone(employeeDTO.getPhone());
            employee.setPersonalPhone(employeeDTO.getPersonalPhone());
            employee.setPosition(employeeDTO.getPosition());
            employee.setEmail(employeeDTO.getEmail());
            return employeeService.save(employee).flatMap(e -> Mono.just(new EmployeeDTO(e)));
        });
    }

    @GetMapping("/guide/pdf")
    public Mono<String> guidePDF(@ModelAttribute List<DivisionNode> list){
        log.info("incoming {}: ",list);
        return Mono.just("PDF");
    }

    // ==================== DEPARTMENT CRUD ====================

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/department/add")
    public Mono<DepartmentDTO> addDepartment(@RequestBody Department department){
        log.info("add department [{}]", department);
        return departmentService.create(department).flatMap(saved ->
            Mono.just(new DepartmentDTO(saved))
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/department/edit")
    public Mono<DepartmentDTO> editDepartment(@RequestBody Department department){
        log.info("edit department [{}]", department);
        return departmentService.update(department).flatMap(updated ->
            Mono.just(new DepartmentDTO(updated))
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @DeleteMapping("/department/{id}")
    public Mono<String> deleteDepartment(@PathVariable long id){
        log.info("delete department id=[{}]", id);
        return departmentService.getBy(id).flatMap(department -> {
            // удаляем все отделы департамента
            return divisionService.getAllByDepartmentId(department.getId()).flatMap(division ->
                employeeService.removeDivision(division).collectList().flatMap(employees -> {
                    log.info("unpinned {} employees from division [{}]", employees.size(), division.getId());
                    return divisionService.deleteBy(division.getId());
                })
            ).collectList().flatMap(divisions -> {
                log.info("deleted {} divisions", divisions.size());
                // отвязываем сотрудников департамента
                return employeeService.removeDepartment(department).collectList().flatMap(employees -> {
                    log.info("unpinned {} employees from department", employees.size());
                    return departmentService.deleteBy(department.getId());
                });
            });
        }).flatMap(deleted -> Mono.just("OK"));
    }

    // ==================== DIVISION CRUD ====================

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/division/add")
    public Mono<DivisionDTO> addDivision(@RequestBody Division division){
        log.info("add division [{}]", division);
        return divisionService.create(division).flatMap(saved ->
            departmentService.addDivision(saved).flatMap(department ->
                Mono.just(new DivisionDTO(saved))
            )
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/division/edit")
    public Mono<DivisionDTO> editDivision(@RequestBody Division division){
        log.info("edit division [{}]", division);
        return divisionService.getBy(division.getId()).flatMap(original ->
            divisionService.update(division).flatMap(updated ->
                departmentService.resetDivision(original, updated).flatMap(dep ->
                    Mono.just(new DivisionDTO(updated))
                )
            )
        );
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @DeleteMapping("/division/{id}")
    public Mono<String> deleteDivision(@PathVariable long id){
        log.info("delete division id=[{}]", id);
        return divisionService.getBy(id).flatMap(division ->
            employeeService.removeDivision(division).collectList().flatMap(employees -> {
                log.info("unpinned {} employees from division", employees.size());
                return divisionService.deleteBy(division.getId()).flatMap(deleted ->
                    departmentService.removeDivision(deleted).flatMap(dep -> {
                        log.info("division removed from department [{}]", dep.getId());
                        return Mono.just("OK");
                    })
                );
            })
        );
    }

    // ==================== REORDER ====================

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/department/reorder")
    public Mono<String> reorderDepartments(@RequestBody List<Department> departments){
        return Flux.fromIterable(departments).flatMap(d ->
            departmentService.getBy(d.getId()).flatMap(original -> {
                original.setNumber(d.getNumber());
                return departmentService.create(original);
            })
        ).collectList().flatMap(l -> Mono.just("OK"));
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/division/reorder")
    public Mono<String> reorderDivisions(@RequestBody List<Division> divisions){
        return Flux.fromIterable(divisions).flatMap(d ->
            divisionService.getBy(d.getId()).flatMap(original -> {
                original.setNumber(d.getNumber());
                return divisionService.create(original);
            })
        ).collectList().flatMap(l -> Mono.just("OK"));
    }

    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    @PostMapping("/employee/reorder")
    public Mono<String> reorderEmployees(@RequestBody List<Employee> employees){
        return Flux.fromIterable(employees).flatMap(e ->
            employeeService.getBy(e.getId()).flatMap(original -> {
                original.setNumber(e.getNumber());
                return employeeService.save(original);
            })
        ).collectList().flatMap(l -> Mono.just("OK"));
    }

    // ==================== CATEGORY / TROUBLE CRUD ====================

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/category/add")
    public Mono<Category> addCategory(@RequestBody TicketDataTransferObject dto){
        return troubleTicketService.saveCategory(dto);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/category/edit/{id}")
    public Mono<Category> editCategory(@PathVariable int id, @RequestBody TicketDataTransferObject dto){
        return troubleTicketService.updateCategory(dto, id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/category/{id}")
    public Mono<String> deleteCategory(@PathVariable int id){
        return troubleTicketService.deleteCategoryById(id).flatMap(c -> Mono.just("OK"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/trouble/add")
    public Mono<Category> addTrouble(@RequestBody TicketDataTransferObject dto){
        return troubleTicketService.saveTroubleInCategory(dto);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/trouble/edit/{id}")
    public Mono<Trouble> editTrouble(@PathVariable int id, @RequestBody TicketDataTransferObject dto){
        return troubleTicketService.updateTrouble(dto, id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/trouble/{id}")
    public Mono<String> deleteTrouble(@PathVariable int id){
        return troubleTicketService.deleteTroubleById(id).flatMap(t -> Mono.just("OK"));
    }

    // ==================== KPI ====================

    @GetMapping("/search/implementers")
    public Flux<ImplementerDataTransferObject> searchImplementers(
            @AuthenticationPrincipal Implementer currentUser,
            @RequestParam(required = false) Long unitId){
        return implementerService.getAll()
                .filter(i -> orgTreeCache.canViewPeople(currentUser, i.getOrgUnitId()))
                .filter(i -> unitId == null || unitId.equals(i.getOrgUnitId()))
                .map(ImplementerDataTransferObject::new);
    }

    @GetMapping("/kpi/data")
    public Flux<KpiEntry> kpiData(
            @AuthenticationPrincipal Implementer currentUser,
            @RequestParam(required = false) Long unitId,
            @RequestParam(defaultValue = "0") int empId,
            @RequestParam String from,
            @RequestParam String to){
        LocalDate dateFrom = LocalDate.parse(from);
        LocalDate dateTo = LocalDate.parse(to);
        return taskService.getKpiData(currentUser, unitId, empId, dateFrom, dateTo);
    }

    // ==================== EXCEL REPORT ====================

    @GetMapping("/report/excel")
    public Mono<Void> exportExcel(
            org.springframework.web.server.ServerWebExchange exchange,
            @AuthenticationPrincipal net.security.infosec.models.entity.Implementer currentUser,
            @RequestParam(defaultValue = "week") String mode,
            @RequestParam(defaultValue = "-1") int userId,
            @RequestParam(required = false) String dateFrom,
            @RequestParam(required = false) String dateTo) {

        // -1 = текущий пользователь, 0 = все, иначе конкретный ID
        int effectiveUserId = (userId == -1 && currentUser != null) ? currentUser.getId() : userId;

        var response = exchange.getResponse();
        response.getHeaders().setContentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        response.getHeaders().set("Content-Disposition", "attachment; filename=report.xlsx");

        return excelReportService.generateReport(mode, effectiveUserId, dateFrom, dateTo)
            .flatMap(bytes -> {
                var buffer = response.bufferFactory().wrap(bytes);
                return response.writeWith(reactor.core.publisher.Mono.just(buffer));
            });
    }

    // ======== Job System API ========

    @GetMapping("/systems")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<Map<String, Object>> getSystems(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String type) {
        return jobSystemService.getSystems(search, type, page, size);
    }

    @GetMapping("/system/{uuid}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<JobSystemDTO> getSystem(@PathVariable UUID uuid) {
        return jobSystemService.getById(uuid);
    }

    @PostMapping("/system")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<JobSystemDTO> createSystem(@RequestBody JobSystemDTO dto) {
        return jobSystemService.create(dto);
    }

    @PutMapping("/system/{uuid}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<JobSystemDTO> updateSystem(@PathVariable UUID uuid, @RequestBody JobSystemDTO dto) {
        return jobSystemService.update(uuid, dto);
    }

    @DeleteMapping("/system/{uuid}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<String> deleteSystem(@PathVariable UUID uuid) {
        return jobSystemService.delete(uuid);
    }

    @GetMapping("/system/{uuid}/employees")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Flux<EmployeeDTO> getSystemEmployees(@PathVariable UUID uuid) {
        return jobSystemService.getEmployees(uuid);
    }

    @PostMapping("/system/{uuid}/employees")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<EmployeeDTO> addSystemEmployee(@PathVariable UUID uuid, @RequestParam long employeeId) {
        return jobSystemService.addEmployee(uuid, employeeId);
    }

    @DeleteMapping("/system/{uuid}/employees/{employeeId}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<Void> removeSystemEmployee(@PathVariable UUID uuid, @PathVariable long employeeId) {
        return jobSystemService.removeEmployee(uuid, employeeId);
    }

    @GetMapping("/system/{uuid}/employees/{employeeId}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<EmployeeJobSystemDTO> getSystemEmployeeBinding(@PathVariable UUID uuid, @PathVariable long employeeId) {
        return jobSystemService.getBinding(uuid, employeeId);
    }

    @PutMapping("/system/{uuid}/employees/{employeeId}")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<EmployeeJobSystemDTO> updateSystemEmployeeBinding(@PathVariable UUID uuid, @PathVariable long employeeId, @RequestBody EmployeeJobSystemDTO dto) {
        return jobSystemService.updateBinding(uuid, employeeId, dto);
    }

    @GetMapping("/report/systems")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Flux<SystemReportDTO> getReportSystems(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String employee,
            @RequestParam(required = false, defaultValue = "ALL") String status) {
        return jobSystemService.getReport(search, type, employee, status);
    }

    @GetMapping("/report/systems/stats")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<Map<String, Object>> getReportSystemsStats(
            @RequestParam(required = false, defaultValue = "ALL") String type) {
        return jobSystemService.getReportStats(type);
    }

    @GetMapping("/report/systems/excel")
    @PreAuthorize("@securityCheck.canManageSystems(principal)")
    public Mono<org.springframework.http.ResponseEntity<byte[]>> exportReportSystems(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String employee,
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false) String systems) {
        return excelReportService.exportSystemsReport(search, type, employee, status, systems)
            .map(bytes -> org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=systems_report.xlsx")
                .header(org.springframework.http.HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .body(bytes));
    }

    @PostMapping("/admin/sync-directory")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Map<String, Object>> syncDirectory() {
        return Mono.fromCallable(() -> ldapSyncService.syncAll())
            .subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic());
    }

    @GetMapping("/admin/settings/ldap-sync")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Boolean> getLdapSyncEnabled() {
        return appSettingsService.isLdapSyncEnabled();
    }

    @PutMapping("/admin/settings/ldap-sync")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Void> setLdapSyncEnabled(@RequestBody Map<String, Boolean> body) {
        return appSettingsService.setLdapSyncEnabled(body.getOrDefault("enabled", false));
    }

    @GetMapping("/admin/settings/ldap-config")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Map<String, String>> getLdapConfig() {
        return appSettingsService.getLdapConfig();
    }

    @PutMapping("/admin/settings/ldap-config")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Void> saveLdapConfig(@RequestBody Map<String, String> config) {
        return appSettingsService.saveLdapConfig(config);
    }

    @PostMapping("/admin/settings/ldap-test")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Map<String, Object>> testLdapConnection() {
        return Mono.fromCallable(() -> {
            String error = dynamicLdap.testConnection();
            Map<String, Object> result = new java.util.LinkedHashMap<>();
            if (error == null) result.put("ok", true);
            else { result.put("ok", false); result.put("error", error); }
            return result;
        }).subscribeOn(reactor.core.scheduler.Schedulers.boundedElastic());
    }

    @GetMapping("/admin/settings/audit-retention")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Map<String, Integer>> getAuditRetention() {
        return appSettingsService.getAuditRetentionDays().map(days -> Map.of("days", days));
    }

    @PutMapping("/admin/settings/audit-retention")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Void> setAuditRetention(@RequestBody Map<String, Integer> body) {
        return appSettingsService.setAuditRetentionDays(body.getOrDefault("days", 180));
    }

    // ==================== ASSIGNED TASKS API ====================

    @GetMapping("/tasks/assigned")
    public Flux<AssignedTaskDTO> getAssignedTasks(
            @AuthenticationPrincipal Implementer currentUser,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) LocalDate dateFrom,
            @RequestParam(required = false) LocalDate dateTo,
            @RequestParam(required = false) Integer initiatorId,
            @RequestParam(required = false) String urgency,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return taskService.getAssignedTasks(currentUser.getId(), search, dateFrom, dateTo, initiatorId, urgency, page, size);
    }

    @GetMapping("/tasks/initiated")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP')")
    public Flux<AssignedTaskDTO> getInitiatedTasks(
            @AuthenticationPrincipal Implementer currentUser,
            @RequestParam(defaultValue = "false") boolean closed,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) LocalDate dateFrom,
            @RequestParam(required = false) LocalDate dateTo,
            @RequestParam(required = false) Integer implementerId,
            @RequestParam(required = false) String urgency,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return taskService.getInitiatedTasks(currentUser.getId(), closed, search, dateFrom, dateTo, implementerId, urgency, page, size);
    }

    @GetMapping("/tasks/{id}")
    public Mono<AssignedTaskDTO> getTaskDetail(@PathVariable int id) {
        return taskService.getTaskDetail(id);
    }

    @PostMapping("/tasks")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP')")
    public Flux<AssignedTaskDTO> createTask(@AuthenticationPrincipal Implementer currentUser,
                                             @RequestBody CreateTaskRequest request) {
        return taskService.createAssignedTask(request, currentUser.getId());
    }

    @PostMapping("/tasks/{id}/accept")
    public Mono<AssignedTaskDTO> acceptTask(@PathVariable int id,
                                             @AuthenticationPrincipal Implementer currentUser) {
        return taskService.acceptTask(id, currentUser.getId());
    }

    @PostMapping("/tasks/{id}/close")
    public Mono<AssignedTaskDTO> closeTask(@PathVariable int id,
                                            @AuthenticationPrincipal Implementer currentUser,
                                            @RequestBody CloseTaskRequest request) {
        return taskService.closeTask(id, currentUser.getId(), request.getComment());
    }

    @GetMapping("/tasks/available-implementers")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP')")
    public Flux<ImplementerDataTransferObject> getAvailableImplementers(@AuthenticationPrincipal Implementer currentUser) {
        return taskService.getAvailableImplementers(currentUser.getId())
                .map(ImplementerDataTransferObject::new);
    }

    @GetMapping("/tasks/initiators")
    public Flux<ImplementerDataTransferObject> getInitiators(@AuthenticationPrincipal Implementer currentUser) {
        return taskService.getInitiatorsForAssignedTasks(currentUser.getId())
                .map(ImplementerDataTransferObject::new);
    }

    @GetMapping("/tasks/assignees")
    @PreAuthorize("hasAnyRole('MANAGER','MANAGER_ADN_KEP')")
    public Flux<ImplementerDataTransferObject> getAssignees(@AuthenticationPrincipal Implementer currentUser) {
        return taskService.getAssigneesForInitiatedTasks(currentUser.getId())
                .map(ImplementerDataTransferObject::new);
    }

    @GetMapping("/search/troubles")
    public Flux<Trouble> searchTroubles(@RequestParam int categoryId) {
        return troubleTicketService.getTroublesByCategory(categoryId);
    }

    // ==================== TICKER TIPS ====================

    @GetMapping("/ticker-tips")
    public Mono<java.util.List<String>> getTickerTips() {
        return appSettingsService.getTickerTips();
    }

    // ==================== RSS NEWS ====================

    @GetMapping("/rss/news")
    public Mono<java.util.List<RssItem>> getRssNews() {
        return rssService.fetchNews();
    }

    // ==================== TICKER TIPS ADMIN ====================

    @GetMapping("/admin/ticker-tips")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<java.util.List<String>> adminGetTickerTips() {
        return appSettingsService.getTickerTips();
    }

    @PostMapping("/admin/ticker-tips")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Void> adminSaveTickerTips(@RequestBody java.util.List<String> tips) {
        return appSettingsService.saveTickerTips(tips);
    }
}
