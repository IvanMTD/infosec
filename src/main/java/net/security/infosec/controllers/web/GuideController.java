package net.security.infosec.controllers.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.DepartmentDTO;
import net.security.infosec.models.dto.DivisionDTO;
import net.security.infosec.models.dto.EmployeeDTO;
import net.security.infosec.models.dto.GuideDTO;
import net.security.infosec.models.dto.OrgUnitNode;
import net.security.infosec.models.entity.Department;
import net.security.infosec.models.entity.Division;
import net.security.infosec.models.entity.Employee;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.services.DepartmentService;
import net.security.infosec.services.DivisionService;
import net.security.infosec.services.EmployeeService;
import net.security.infosec.services.OrgUnitService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.validation.Errors;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.result.view.Rendering;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/guide")
public class GuideController {

    private final DepartmentService departmentService;
    private final DivisionService divisionService;
    private final EmployeeService employeeService;
    private final OrgUnitService orgUnitService;

    @GetMapping("/list")
    public Mono<Rendering> showGuide(@RequestParam(name = "unitId", required = false) Long unitId,
                                     @RequestParam(name = "q", required = false) String q) {
        return Mono.zip(orgUnitService.findAll().collectList(), employeeService.getAll().collectList())
                .map(tuple -> {
                    List<OrgUnit> units = tuple.getT1();
                    List<Employee> employees = tuple.getT2();

                    Map<Long, OrgUnitNode> nodes = new LinkedHashMap<>();
                    List<OrgUnitNode> roots = new ArrayList<>();
                    for (OrgUnit unit : units) {
                        if (!unit.isActive()) {
                            continue;
                        }
                        nodes.put(unit.getId(), new OrgUnitNode(unit));
                    }
                    for (OrgUnit unit : units) {
                        if (!unit.isActive()) {
                            continue;
                        }
                        OrgUnitNode node = nodes.get(unit.getId());
                        if (unit.getParentId() != null && nodes.containsKey(unit.getParentId())) {
                            nodes.get(unit.getParentId()).addChild(node);
                        } else {
                            roots.add(node);
                        }
                    }
                    for (Employee employee : employees) {
                        if (employee.getOrgUnitId() != null && nodes.containsKey(employee.getOrgUnitId())) {
                            nodes.get(employee.getOrgUnitId()).addEmployee(new EmployeeDTO(employee));
                        }
                    }

                    Comparator<OrgUnitNode> byNumber = Comparator
                            .comparingInt(OrgUnitNode::getNumber)
                            .thenComparing(OrgUnitNode::getTitle, String.CASE_INSENSITIVE_ORDER);
                    roots.sort(byNumber);
                    nodes.values().forEach(node -> {
                        node.getChildren().sort(byNumber);
                        node.getEmployees().sort(Comparator.comparing(EmployeeDTO::getFullName, String.CASE_INSENSITIVE_ORDER));
                    });

                    OrgUnitNode current = unitId != null
                            ? nodes.get(unitId)
                            : (roots.isEmpty() ? null : roots.get(0));

                    List<OrgUnitNode> breadcrumbs = new ArrayList<>();
                    if (current != null && current.getPath() != null) {
                        for (String part : current.getPath().split("/")) {
                            if (!part.isBlank()) {
                                OrgUnitNode node = nodes.get(Long.parseLong(part));
                                if (node != null) {
                                    breadcrumbs.add(node);
                                }
                            }
                        }
                    }

                    List<EmployeeDTO> visible;
                    if (q != null && !q.isBlank()) {
                        String needle = q.trim().toLowerCase();
                        visible = employees.stream()
                                .filter(employee -> contains(employee.getFullName(), needle)
                                        || contains(employee.getPosition(), needle)
                                        || contains(employee.getEmail(), needle)
                                        || contains(employee.getPhone(), needle))
                                .map(EmployeeDTO::new)
                                .limit(200)
                                .toList();
                    } else {
                        visible = current == null ? List.of() : current.getEmployees();
                    }

                    List<OrgUnit> allUnits = new ArrayList<>(units);
                    allUnits.removeIf(unit -> !unit.isActive());
                    allUnits.sort(Comparator.comparing(OrgUnit::getPath));

                    return Rendering.view("template")
                            .modelAttribute("title", "Справочник")
                            .modelAttribute("index", "guide-page")
                            .modelAttribute("roots", roots)
                            .modelAttribute("current", current)
                            .modelAttribute("breadcrumbs", breadcrumbs)
                            .modelAttribute("employees", visible)
                            .modelAttribute("allUnits", allUnits)
                            .modelAttribute("search", q == null ? "" : q)
                            .build();
                });
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }

    @GetMapping("/unit/add/form")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addUnitPage(@RequestParam(name = "parentId", required = false) Long parentId) {
        return orgUnitService.findAll().collectList().map(units -> {
            units.sort(Comparator.comparing(OrgUnit::getPath));
            OrgUnit unit = new OrgUnit();
            unit.setParentId(parentId);
            return Rendering.view("template")
                    .modelAttribute("title", "Добавить подразделение")
                    .modelAttribute("index", "unit-add-page")
                    .modelAttribute("unit", unit)
                    .modelAttribute("allUnits", units)
                    .build();
        });
    }

    @PostMapping("/unit/add")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addUnit(@ModelAttribute(name = "unit") OrgUnit unit) {
        return orgUnitService.create(unit)
                .map(saved -> Rendering.redirectTo("/guide/list?unitId=" + saved.getId()).build());
    }

    @GetMapping("/unit/edit")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editUnitPage(@RequestParam(name = "id") long id) {
        return Mono.zip(orgUnitService.get(id), orgUnitService.findAll().collectList())
                .map(tuple -> {
                    List<OrgUnit> units = tuple.getT2();
                    units.sort(Comparator.comparing(OrgUnit::getPath));
                    return Rendering.view("template")
                            .modelAttribute("title", "Изменить подразделение")
                            .modelAttribute("index", "unit-edit-page")
                            .modelAttribute("unit", tuple.getT1())
                            .modelAttribute("allUnits", units)
                            .build();
                });
    }

    @PostMapping("/unit/edit")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editUnit(@ModelAttribute(name = "unit") OrgUnit unit) {
        Long newParentId = unit.getNewParentId();
        return orgUnitService.updateDetails(unit)
                .flatMap(saved -> Objects.equals(saved.getParentId(), newParentId)
                        ? Mono.just(saved)
                        : orgUnitService.move(saved.getId(), newParentId))
                .map(saved -> Rendering.redirectTo("/guide/list?unitId=" + saved.getId()).build());
    }

    @GetMapping("/unit/delete")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> deleteUnit(@RequestParam(name = "id") long id) {
        return orgUnitService.get(id).flatMap(unit -> {
            Long parentId = unit.getParentId();
            return orgUnitService.delete(id).then(Mono.just(
                    Rendering.redirectTo(parentId == null ? "/guide/list" : "/guide/list?unitId=" + parentId).build()));
        });
    }

    @GetMapping("/employee/add/form")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addEmployeePage(@RequestParam(name = "unitId", required = false) Long unitId) {
        return orgUnitService.findAll().collectList().map(units -> {
            units.sort(Comparator.comparing(OrgUnit::getPath));
            Employee employee = new Employee();
            employee.setOrgUnitId(unitId);
            return Rendering.view("template")
                    .modelAttribute("title", "Add employee")
                    .modelAttribute("index", "employee-add-page")
                    .modelAttribute("employee", employee)
                    .modelAttribute("orgUnitList", units)
                    .build();
        });
    }

    @PostMapping("/employee/add")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addEmployee(@ModelAttribute(name = "employee") @Valid Employee employee, Errors errors) {
        if (errors.hasErrors()) {
            return orgUnitService.findAll().collectList().map(units -> {
                units.sort(Comparator.comparing(OrgUnit::getPath));
                return Rendering.view("template")
                        .modelAttribute("title", "Add employee")
                        .modelAttribute("index", "employee-add-page")
                        .modelAttribute("employee", employee)
                        .modelAttribute("orgUnitList", units)
                        .build();
            });
        }
        return employeeService.create(employee).flatMap(saved -> {
            log.info("employee has been saved [{}]", saved);
            return Mono.just(Rendering.redirectTo("/admin/employees").build());
        });
    }

    @GetMapping("/employee/edit/page")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editEmployeePage(@RequestParam(name = "employee") long id) {
        return Mono.zip(employeeService.getBy(id), orgUnitService.findAll().collectList()).map(tuple -> {
            List<OrgUnit> units = tuple.getT2();
            units.sort(Comparator.comparing(OrgUnit::getPath));
            return Rendering.view("template")
                    .modelAttribute("title", "Employee edit")
                    .modelAttribute("index", "employee-edit-page")
                    .modelAttribute("employee", tuple.getT1())
                    .modelAttribute("orgUnitList", units)
                    .build();
        });
    }

    @PostMapping("/employee/edit")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editEmployee(@ModelAttribute(name = "employee") @Valid Employee employee, Errors errors) {
        if (errors.hasErrors()) {
            return orgUnitService.findAll().collectList().map(units -> {
                units.sort(Comparator.comparing(OrgUnit::getPath));
                return Rendering.view("template")
                        .modelAttribute("title", "Employee edit")
                        .modelAttribute("index", "employee-edit-page")
                        .modelAttribute("employee", employee)
                        .modelAttribute("orgUnitList", units)
                        .build();
            });
        }
        log.info("try saved [{}]", employee);
        return employeeService.update(employee).flatMap(updated -> {
            log.info("employee has been updated [{}]", updated);
            return Mono.just(Rendering.redirectTo("/admin/employees").build());
        });
    }

    @GetMapping("/employee/delete")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> deleteEmployee(@RequestParam(name = "employee") long id){
        return employeeService.deleteBy(id).flatMap(deleted -> {
            log.info("employee has been deleted from db [{}]", deleted);
            return Mono.just(Rendering.redirectTo("/admin/employees").build());
        });
    }

    @GetMapping("/division/add/form")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addDivisionPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Add division")
                        .modelAttribute("index","division-add-page")
                        .modelAttribute("departmentList", departmentService.getAll())
                        .modelAttribute("division",new Division())
                        .build()
        );
    }

    @PostMapping("/division/add")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addDivision(@ModelAttribute(name = "division") @Valid Division division, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Add division")
                            .modelAttribute("index","division-add-page")
                            .modelAttribute("departmentList", departmentService.getAll())
                            .modelAttribute("division", division)
                            .build()
            );
        }else{
            return divisionService.create(division).flatMap(saved -> {
                log.info("sub-structure saved [{}]",saved);
                return departmentService.addDivision(saved).flatMap(updated -> {
                    log.info("department updated [{}]",updated);
                    return Mono.just(Rendering.redirectTo("/admin/divisions").build());
                });
            });
        }
    }

    @GetMapping("/division/edit/page")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editDivisionPage(@RequestParam(name = "division") long id){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Division edit")
                        .modelAttribute("index","division-edit-page")
                        .modelAttribute("division",divisionService.getBy(id))
                        .modelAttribute("departmentList", departmentService.getAll())
                        .build()
        );
    }

    @PostMapping("/division/edit")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editDivision(@ModelAttribute(name = "division") @Valid Division division, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Division edit")
                            .modelAttribute("index","division-edit-page")
                            .modelAttribute("division",division)
                            .modelAttribute("departmentList", departmentService.getAll())
                            .build()
            );
        }else{
            return divisionService.getBy(division.getId()).flatMap(original -> {
                log.info("found original division [{}]",original);
                return divisionService.update(division).flatMap(divisionUpdated -> {
                    log.info("division updated [{}]",divisionUpdated);
                    return departmentService.resetDivision(original,division).flatMap(departmentUpdated -> {
                        log.info("new department updated [{}]",departmentUpdated);
                        return Mono.just(Rendering.redirectTo("/admin/divisions").build());
                    });
                });
            });
        }
    }

    @GetMapping("/division/delete")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> deleteDivision(@RequestParam(name = "division") long id){
        return removeDivision(id).flatMap(deleted -> {
            return departmentService.removeDivision(deleted).flatMap(department -> {
                if(department.getId() != 0) {
                    log.info("department has updated [{}]", department);
                }
                return Mono.just(Rendering.redirectTo("/admin/divisions").build());
            });
        });
    }

    @GetMapping("/department/add/form")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addDepartmentPage(){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Add structure")
                        .modelAttribute("index","structure-add-page")
                        .modelAttribute("department",new Department())
                        .build()
        );
    }

    @PostMapping("/department/add")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> addDepartment(@ModelAttribute(name = "department") @Valid Department department, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Add structure")
                            .modelAttribute("index","structure-add-page")
                            .modelAttribute("department",department)
                            .build()
            );
        }else{
            return departmentService.create(department).flatMap(saved -> {
                log.info("structure saved [{}]",saved);
                return Mono.just(Rendering.redirectTo("/admin/departments").build());
            });
        }
    }

    @GetMapping("/department/edit/page")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editDepartmentPage(@RequestParam(name = "department") long id){
        return Mono.just(
                Rendering.view("template")
                        .modelAttribute("title","Structure edit")
                        .modelAttribute("index","structure-edit-page")
                        .modelAttribute("department",departmentService.getBy(id))
                        .build()
        );
    }

    @PostMapping("/department/edit")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> editDepartment(@ModelAttribute(name = "department") @Valid Department department, Errors errors){
        if(errors.hasErrors()){
            return Mono.just(
                    Rendering.view("template")
                            .modelAttribute("title","Structure edit")
                            .modelAttribute("index","structure-edit-page")
                            .modelAttribute("department",department)
                            .build()
            );
        }else{
            return departmentService.update(department).flatMap(updated -> {
                log.info("structure updated [{}]",updated);
                return Mono.just(Rendering.redirectTo("/admin/departments").build());
            });
        }
    }

    @GetMapping("/department/delete")
    @PreAuthorize("hasAnyRole('ADMIN','GUIDE_ADMIN')")
    public Mono<Rendering> deleteDepartment(@RequestParam(name = "department") long id){
        return departmentService.deleteBy(id).flatMap(deleted -> {
            log.info("department deleted from db [{}]",deleted);
            return employeeService.removeDepartment(deleted).collectList().flatMap(l -> {
                if(l.size() != 0){
                    for(Employee employee : l){
                        log.info("employer has updated [{}]",employee);
                    }
                }
                return Mono.just(deleted);
            });
        }).flatMap(deleted -> {
            return removeDivisions(deleted.getId()).collectList().flatMap(l -> {
                if(l.size() != 0){
                    for(Division division : l){
                        log.info("division has been deleted [{}]", division);
                    }
                }
                return Mono.just(Rendering.redirectTo("/admin/departments").build());
            });
        });
    }

    private Flux<DepartmentDTO> getCompleteDepartments(){
        return departmentService.getAll().flatMap(department -> getCompleteDepartment(department.getId()));
    }

    private Mono<DepartmentDTO> getCompleteDepartment(long id){
        return departmentService.getBy(id).flatMap(department -> {
            DepartmentDTO departmentDTO = new DepartmentDTO(department);
            return divisionService.getAllByDepartmentId(department.getId()).flatMap(division -> {
                DivisionDTO divisionDTO = new DivisionDTO(division);
                return Mono.just(divisionDTO);
            }).collectList().flatMap(l -> {
                l = l.stream().sorted(Comparator.comparing(DivisionDTO::getNumber)).collect(Collectors.toList());
                departmentDTO.setDivisions(l);
                return Mono.just(departmentDTO);
            });
        });
    }

    private Mono<Employee> getCompleteEmployee(long id){
        return employeeService.getBy(id).flatMap(original -> {
            Employee employee = new Employee(original);
            if(original.getDivisionId() != 0){
                return departmentService.getByIn(original.getDivisionId()).flatMap(department -> {
                    employee.setDepartmentId(department.getId());
                    return Mono.just(employee);
                });
            }else{
                return Mono.just(employee);
            }
        });
    }

    private Flux<Division> removeDivisions(Long departmentId){
        return divisionService.getAllByDepartmentId(departmentId).flatMap(division -> removeDivision(division.getId())).switchIfEmpty(Flux.fromIterable(new ArrayList<>()));
    }

    private Mono<Division> removeDivision(long id){
        return divisionService.deleteBy(id).flatMap(deleted -> {
            log.info("division has been deleted [{}]",deleted);
            return employeeService.removeDivision(deleted).collectList().flatMap(l -> {
                if(l.size() != 0){
                    for(Employee employee : l){
                        log.info("employee has updated [{}]",employee);
                    }
                }
                return Mono.just(deleted);
            });
        });
    }

    private Mono<GuideDTO> createGuide(){
        return Mono.just(new GuideDTO()).flatMap(guide -> {
            return departmentService.getAll().flatMap(department -> {
                DepartmentDTO departmentDTO = new DepartmentDTO(department);
                return employeeService.getAllByDepartmentId(department.getId()).collectList().flatMap(l -> {
                    List<EmployeeDTO> employeeDTOList = new ArrayList<>();
                    for(Employee employee : l){
                        employeeDTOList.add(new EmployeeDTO(employee));
                    }
                    departmentDTO.setEmployees(employeeDTOList);
                    return Mono.just(departmentDTO);
                });
            }).flatMap(departmentDTO -> {
                return divisionService.getAllByDepartmentId(departmentDTO.getId()).flatMap(division -> {
                    DivisionDTO divisionDTO = new DivisionDTO(division);
                    return employeeService.getAllByDivisionId(division.getId()).collectList().flatMap(l -> {
                        List<EmployeeDTO> employeeDTOList = new ArrayList<>();
                        for(Employee employee : l){
                            employeeDTOList.add(new EmployeeDTO(employee));
                        }
                        divisionDTO.setEmployees(employeeDTOList);
                        return Mono.just(divisionDTO);
                    });
                }).collectList().flatMap(divisionDTOS -> {
                    divisionDTOS = divisionDTOS.stream().sorted(Comparator.comparing(DivisionDTO::getNumber)).collect(Collectors.toList());
                    departmentDTO.setDivisions(divisionDTOS);
                    return Mono.just(departmentDTO);
                });
            }).collectList().flatMap(l -> {
                l = l.stream().sorted(Comparator.comparing(DepartmentDTO::getNumber)).collect(Collectors.toList());
                guide.setDepartments(l);
                return Mono.just(guide);
            });
        });
    }
}
