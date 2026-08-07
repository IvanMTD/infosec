package net.security.infosec.models.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
public class CreateTaskRequest {
    @NotBlank(message = "Название задачи обязательно")
    private String title;

    @NotBlank(message = "Описание задачи обязательно")
    private String description;

    private int categoryId;
    private int troubleId;
    private LocalDate deadline;

    @Size(min = 1, max = 10, message = "Должен быть хотя бы один исполнитель, но не более 10")
    private List<Integer> implementerIds;
}
