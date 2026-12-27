package com.project.taskhub.dto.update;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.project.taskhub.entity.enums.StatusTask;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record TaskUpdateDTO(
        @Pattern(regexp = "(?Us).*\\S.*")
                @Size(max = 120, message = "O título deve ter no máximo 120 caracteres")
                String title,
        @Pattern(regexp = "(?Us).*\\S.*")
                @Size(max = 1000, message = "A descrição deve ter no máximo 1000 caracteres")
                String description,
        StatusTask status,
        LocalDate executionDate) {
    @JsonIgnore
    @AssertTrue(message = "Informe ao menos um campo para atualização.")
    public boolean isUpdateRequested() {
        return title != null || description != null || status != null || executionDate != null;
    }
}
