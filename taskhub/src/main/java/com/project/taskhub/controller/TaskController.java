package com.project.taskhub.controller;

import com.project.taskhub.dto.request.TaskRequestDTO;
import com.project.taskhub.dto.response.TaskResponseDTO;
import com.project.taskhub.dto.update.TaskUpdateDTO;
import com.project.taskhub.entity.enums.StatusTask;
import com.project.taskhub.security.JWTUserData;
import com.project.taskhub.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@SecurityRequirement(name = "bearerAuth")
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT")
@ApiResponse(
        responseCode = "400",
        description = "Entrada inválida",
        content =
                @Content(
                        mediaType = "application/problem+json",
                        schema = @Schema(implementation = ProblemDetail.class),
                        examples =
                                @ExampleObject(
                                        value =
                                                """
 {"type":"about:blank","title":"Bad Request","status":400,"detail":"Requisição inválida.","errors":{"title":"O título não pode estar vazio"}}
 """)))
@ApiResponse(
        responseCode = "401",
        description = "Bearer ausente ou inválido",
        content =
                @Content(
                        mediaType = "application/problem+json",
                        schema = @Schema(implementation = ProblemDetail.class)))
@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @ResponseStatus(HttpStatus.OK)
    @GetMapping
    @Operation(
            summary = "Tarefas do usuário",
            description =
                    "Página inicial 0, tamanho de 1 a 100. Ordenação por id, title, status, executionDate, createdAt ou updatedAt. Exemplo: sort=executionDate,asc.")
    public TaskPage listTasks(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "100") @Min(1) @Max(100) int size,
            @RequestParam(required = false) StatusTask status,
            @ParameterObject @SortDefault(sort = "id", direction = Sort.Direction.DESC) Sort sort,
            @AuthenticationPrincipal JWTUserData user) {
        var allowed = Set.of("id", "title", "status", "executionDate", "createdAt", "updatedAt");
        if ((long) page * size > Integer.MAX_VALUE
                || sort.stream()
                        .anyMatch(
                                order ->
                                        !allowed.contains(order.getProperty())
                                                || order.isIgnoreCase()
                                                        && !order.getProperty().equals("title"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (sort.getOrderFor("id") == null) sort = sort.and(Sort.by("id"));
        var pageable = PageRequest.of(page, size, sort);
        var result = taskService.listTasks(pageable, user.userId(), status);
        return new TaskPage(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast(),
                result.isEmpty(),
                result.getNumberOfElements());
    }

    public record TaskPage(
            List<TaskResponseDTO> content,
            int number,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last,
            boolean empty,
            int numberOfElements) {}

    @ApiResponse(
            responseCode = "404",
            description = "Tarefa não encontrada para este usuário",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ResponseStatus(HttpStatus.OK)
    @GetMapping("/{id}")
    public ResponseEntity<TaskResponseDTO> getTaskById(
            @PathVariable Long id, @AuthenticationPrincipal JWTUserData user) {
        TaskResponseDTO task = taskService.getTaskById(id, user.userId());
        return ResponseEntity.status(HttpStatus.OK).body(task);
    }

    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ResponseEntity<TaskResponseDTO> createTask(
            @Valid @RequestBody TaskRequestDTO dto, @AuthenticationPrincipal JWTUserData user) {
        TaskResponseDTO created = taskService.saveTask(dto, user.userId());
        return ResponseEntity.created(URI.create("/api/tasks/" + created.id())).body(created);
    }

    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Cria de 1 a 36 ocorrências MENSAL",
            description =
                    "executionDate é a âncora original. Dias ausentes usam o último dia do mês.")
    @PostMapping("/recurrent")
    public ResponseEntity<List<TaskResponseDTO>> createRecurringTask(
            @Valid @RequestBody TaskRequestDTO dto, @AuthenticationPrincipal JWTUserData user) {
        List<TaskResponseDTO> response = taskService.saveRecurringTask(dto, user.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ApiResponse(
            responseCode = "404",
            description = "Tarefa não encontrada para este usuário",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "409",
            description = "Versão desatualizada ou transição não permitida",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ResponseStatus(HttpStatus.OK)
    @PutMapping("/{id}")
    public ResponseEntity<TaskResponseDTO> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody TaskUpdateDTO dto,
            @AuthenticationPrincipal JWTUserData user) {
        TaskResponseDTO updated = taskService.updateTask(id, dto, user.userId());
        return ResponseEntity.status(HttpStatus.OK).body(updated);
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(
            responseCode = "404",
            description = "Tarefa não encontrada para este usuário",
            content =
                    @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(
            @PathVariable Long id, @AuthenticationPrincipal JWTUserData user) {
        taskService.deleteTask(id, user.userId());
        return ResponseEntity.noContent().build();
    }
}
