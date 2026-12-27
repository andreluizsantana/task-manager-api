package com.project.taskhub.dto.response;

import com.project.taskhub.entity.enums.StatusTask;
import com.project.taskhub.entity.enums.TipoRecorrencia;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(
        example =
                """
 {"id":1,"title":"Revisar relatório","description":"Fechamento","recurrenceType":"UNICA","status":"PENDENTE","executionDate":"2028-01-31","createdAt":"2028-01-02T10:00:00","updatedAt":"2028-01-02T10:00:00","occurrence":null,"taskGroup":null}
 """)
public record TaskResponseDTO(
        Long id,
        String title,
        String description,
        StatusTask status,
        TipoRecorrencia recurrenceType,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer occurrence,
        LocalDate executionDate,
        TaskGroupResponseDTO taskGroup) {}
