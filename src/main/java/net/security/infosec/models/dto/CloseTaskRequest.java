package net.security.infosec.models.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class CloseTaskRequest {
    @NotBlank(message = "Комментарий о выполненной работе обязателен")
    private String comment;
}
