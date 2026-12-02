package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.PersonDTO;
import net.security.infosec.models.entity.Department;
import net.security.infosec.models.entity.Division;
import net.security.infosec.models.entity.Employee;
import net.security.infosec.models.entity.OrgUnit;
import net.security.infosec.repositories.EmployeeRepository;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmployeeService {
    private final EmployeeRepository employeeRepository;

    public Mono<Employee> save(Employee employee){
        return employeeRepository.save(employee);
    }

    public Flux<Employee> getAll() {
        return employeeRepository.findAll().collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getNumber)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Employee> getAllActual() {
        return employeeRepository.findAll().collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getNumber)).collect(Collectors.toList());
            List<Employee> employees = new ArrayList<>();
            for(Employee employee : l){
                if(employee.getOrgUnitId() != null){
                    employees.add(employee);
                }
            }
            return Flux.fromIterable(employees);
        }).flatMapSequential(Mono::just);
    }

    public Mono<Employee> create(Employee employee) {
        return Mono.just(employee).flatMap(e -> {
            e.setDepartmentId(0);
            e.setDivisionId(0);
            return employeeRepository.save(e);
        });
    }

    public Mono<Employee> setup(PersonDTO person){
        return Mono.just(new Employee(person)).flatMap(employeeRepository::save);
    }

    public Mono<Employee> getBy(long id) {
        return employeeRepository.findById(id);
    }

    public Mono<Employee> update(Employee employee) {
        return employeeRepository.findById(employee.getId()).flatMap(original -> {
            original.update(employee);
            return employeeRepository.save(original);
        });
    }

    public Mono<Employee> deleteBy(long id) {
        return employeeRepository.findById(id).flatMap(employee -> employeeRepository.delete(employee).then(Mono.just(employee)));
    }

    public Flux<Employee> removeDivision(Division division) {
        return employeeRepository.findByDivisionId(division.getId()).flatMap(employee -> {
            employee.setDivisionId(0);
            return employeeRepository.save(employee);
        }).switchIfEmpty(Flux.fromIterable(new ArrayList<>()));
    }

    public Flux<Employee> removeDepartment(Department deleted) {
        return employeeRepository.findByDepartmentId(deleted.getId()).flatMap(employee -> {
            employee.setDepartmentId(0);
            return employeeRepository.save(employee);
        }).switchIfEmpty(Flux.fromIterable(new ArrayList<>()));
    }

    public Flux<Employee> getAllByDepartmentId(long id) {
        return employeeRepository.findByDepartmentId(id).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getNumber)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Employee> getAllByDivisionId(long id) {
        return employeeRepository.findByDivisionId(id).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getNumber)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Employee> searchFreeEmployees(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        return employeeRepository.findAll()
                .filter(employee -> employee.getOrgUnitId() == null)
                .filter(employee -> q.isEmpty()
                        || employee.getFullName().toLowerCase().contains(q)
                        || (employee.getPosition() != null && employee.getPosition().toLowerCase().contains(q)));
    }

    public Mono<Employee> pinOut(long id) {
        return employeeRepository.findById(id).flatMap(employee -> {
            employee.setDepartmentId(0);
            employee.setDivisionId(0);
            employee.setOrgUnitId(null);
            return employeeRepository.save(employee);
        });
    }

    public Flux<Employee> getAllByOrgUnitId(long id) {
        return employeeRepository.findByOrgUnitId(id).collectList().flatMapMany(l -> {
            l = l.stream().sorted(Comparator.comparing(Employee::getNumber)).collect(Collectors.toList());
            return Flux.fromIterable(l);
        }).flatMapSequential(Mono::just);
    }

    public Flux<Employee> removeFromOrgUnit(OrgUnit unit) {
        return employeeRepository.findByOrgUnitId(unit.getId()).flatMap(employee -> {
            employee.setOrgUnitId(null);
            employee.setDepartmentId(0);
            employee.setDivisionId(0);
            return employeeRepository.save(employee);
        }).switchIfEmpty(Flux.fromIterable(new ArrayList<>()));
    }

    public Flux<Employee> findBySearchData(String search) {
        String parts[] = search.split(" ");
        List<Flux<Employee>> fluxes = new ArrayList<>();
        for(String part : parts){
            String searchData = "%" + part + "%";
            fluxes.add(employeeRepository.findAllByLastnameLikeIgnoreCase(searchData));
            fluxes.add(employeeRepository.findAllByNameLikeIgnoreCase(searchData));
            fluxes.add(employeeRepository.findAllByMiddleNameLikeIgnoreCase(searchData));
            fluxes.add(employeeRepository.findAllByPositionLikeIgnoreCase(searchData));
            fluxes.add(employeeRepository.findAllByEmailLikeIgnoreCase(searchData));
            fluxes.add(employeeRepository.findAllByPhoneLikeIgnoreCase(searchData));
        }

        return globalFilterEmployees(fluxes,parts);
    }

    private Flux<Employee> globalFilterEmployees(List<Flux<Employee>> fluxes, String[] searchParts){
        return Flux.merge(fluxes).distinct().flatMap(employee -> {
            int check = 0;
            for(String part : searchParts){
                if (employee.getLastname().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
                if (employee.getName().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
                if (employee.getMiddleName().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
                if (employee.getPosition().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
                if (employee.getEmail().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
                if (employee.getPhone().toLowerCase().contains(part.toLowerCase())){
                    check++;
                }
            }
            if(check >= searchParts.length){
                return Mono.just(employee);
            }else{
                return Mono.empty();
            }
        });
    }
}
