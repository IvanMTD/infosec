package net.security.infosec.models.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.Trouble;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Data
@NoArgsConstructor
public class TroubleDTO {
    private int id;
    private String title;
    private String description;
    private DepartmentRole departmentRole;
    private Long orgUnitId;
    private List<TaskDTO> tasks = new ArrayList<>();
    private boolean show = true;

    public TroubleDTO(Trouble trouble){
        setId(trouble.getId());
        setTitle(trouble.getName());
        setDescription(trouble.getDescription());
        setDepartmentRole(trouble.getDepartmentRole());
        setOrgUnitId(trouble.getOrgUnitId());
    }

    public void addTask(TaskDTO task){
        tasks.add(task);
    }

    public void sortTasks(){
        tasks = tasks.stream()
            .sorted(Comparator.comparing(TaskDTO::getPlacedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(TaskDTO::getStartTime, Comparator.nullsLast(Comparator.reverseOrder())))
            .collect(Collectors.toList());
    }
}
