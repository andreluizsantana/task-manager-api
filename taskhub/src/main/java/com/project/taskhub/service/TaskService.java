package com.project.taskhub.service;

import com.project.taskhub.dto.mapper.TaskMapper;
import com.project.taskhub.dto.request.TaskRequestDTO;
import com.project.taskhub.dto.response.TaskResponseDTO;
import com.project.taskhub.dto.update.TaskUpdateDTO;
import com.project.taskhub.entity.Task;
import com.project.taskhub.entity.TaskGroup;
import com.project.taskhub.entity.enums.StatusTask;
import com.project.taskhub.entity.enums.TipoRecorrencia;
import com.project.taskhub.exceptions.TaskNotFoundException;
import com.project.taskhub.exceptions.TaskRecurrenceException;
import com.project.taskhub.exceptions.TaskStateException;
import com.project.taskhub.repository.TaskGroupRepository;
import com.project.taskhub.repository.TaskRepository;
import com.project.taskhub.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@Slf4j
public class TaskService {

    private static final int FIRST_OCCURRENCE = 1;
    private static final int MAX_RECURRENCES = 36;
    private final Clock clock;

    private final TaskMapper taskMapper;
    private final TaskRepository taskRepository;
    private final TaskGroupRepository taskGroupRepository;
    private final UserRepository userRepository;

    public TaskService(
            TaskMapper taskMapper,
            TaskRepository taskRepository,
            TaskGroupRepository taskGroupRepository,
            UserRepository userRepository,
            Clock clock) {
        this.clock = clock;
        this.taskMapper = taskMapper;
        this.taskRepository = taskRepository;
        this.taskGroupRepository = taskGroupRepository;
        this.userRepository = userRepository;
    }

    private void validateRecurrence(TipoRecorrencia type, Integer totalRecurrences) {
        if (type != TipoRecorrencia.MENSAL || totalRecurrences == null || totalRecurrences <= 0) {
            throw new TaskRecurrenceException("Dados de recorrência inválidos.");
        }
        if (totalRecurrences > MAX_RECURRENCES) {
            throw new TaskRecurrenceException(
                    "Total de recorrência não pode exceder " + MAX_RECURRENCES + " tarefas.");
        }
    }

    private TaskGroup createTaskGroup(TipoRecorrencia type, Integer totalRecurrences) {
        TaskGroup group = new TaskGroup(type, totalRecurrences);
        return taskGroupRepository.save(group);
    }

    private List<Task> generateRecurringTasks(
            TaskRequestDTO dto, TaskGroup group, Integer totalRecurrences, Long ownerId) {
        var owner = userRepository.getReferenceById(ownerId);
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < totalRecurrences; i++) {
            Task task = taskMapper.toEntity(dto);
            task.setTaskGroup(group);
            task.setOwner(owner);
            task.setOccurrence(i + FIRST_OCCURRENCE);
            task.setExecutionDate(dto.executionDate().plusMonths(i));
            tasks.add(task);
        }
        return tasks;
    }

    public TaskResponseDTO saveTask(TaskRequestDTO dto, Long ownerId) {
        validateDate(dto.executionDate());
        if (dto.recurrenceType() != TipoRecorrencia.UNICA
                || (dto.totalRecurrences() != null && dto.totalRecurrences() != 1)) {
            throw new TaskRecurrenceException(
                    "Use '/api/tasks/recurrent' para tarefas recorrentes.");
        }
        Task task = taskMapper.toEntity(dto);
        task.setOwner(userRepository.getReferenceById(ownerId));
        task = taskRepository.save(task);
        return taskMapper.toDTO(task);
    }

    public List<TaskResponseDTO> saveRecurringTask(TaskRequestDTO dto, Long ownerId) {
        validateRecurrence(dto.recurrenceType(), dto.totalRecurrences());
        if (dto.executionDate() == null) {
            throw new TaskRecurrenceException(
                    "A data inicial é obrigatória para tarefas recorrentes.");
        }
        validateDate(dto.executionDate());
        validateDate(dto.executionDate().plusMonths(dto.totalRecurrences() - 1));
        TaskGroup group = createTaskGroup(dto.recurrenceType(), dto.totalRecurrences());
        List<Task> tasks = generateRecurringTasks(dto, group, dto.totalRecurrences(), ownerId);
        List<Task> saved = taskRepository.saveAll(tasks);

        return saved.stream().map(taskMapper::toDTO).toList();
    }

    private void validateDate(LocalDate date) {
        if (date != null && (date.getYear() < 1 || date.getYear() > 9999))
            throw new TaskRecurrenceException("Ano fora do intervalo 0001 a 9999.");
    }

    @Transactional(readOnly = true)
    public Page<TaskResponseDTO> listTasks(Pageable pageable, Long ownerId, StatusTask status) {
        Page<Task> tasks =
                status == null
                        ? taskRepository.findAllByOwnerId(ownerId, pageable)
                        : taskRepository.findAllByOwnerIdAndStatus(ownerId, status, pageable);
        return tasks.map(taskMapper::toDTO);
    }

    public TaskResponseDTO updateTask(Long id, TaskUpdateDTO dto, Long ownerId) {
        Task task = findOwnedTask(id, ownerId);
        if (dto.status() == StatusTask.NAO_EXECUTADA
                && task.getStatus() != StatusTask.NAO_EXECUTADA) {
            throw new TaskStateException();
        }
        validateDate(dto.executionDate());
        taskMapper.updateEntityFromDto(dto, task);
        Task updated = taskRepository.saveAndFlush(task);
        return taskMapper.toDTO(updated);
    }

    @Transactional(readOnly = true)
    public TaskResponseDTO getTaskById(Long id, Long ownerId) {
        Task task = findOwnedTask(id, ownerId);
        return taskMapper.toDTO(task);
    }

    public void deleteTask(Long id, Long ownerId) {
        Task task = findOwnedTask(id, ownerId);
        TaskGroup group = task.getTaskGroup();
        if (group != null) taskGroupRepository.lockGroup(group.getId());
        taskRepository.delete(task);
        if (group != null && !taskRepository.existsByTaskGroupId(group.getId()))
            taskGroupRepository.delete(group);
    }

    private Task findOwnedTask(Long id, Long ownerId) {
        return taskRepository
                .findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new TaskNotFoundException(id));
    }

    @Scheduled(cron = "1 0 * * * *", zone = "America/Sao_Paulo")
    public int markOverdueTasks() {
        var now = LocalDateTime.now(clock);
        int updated =
                taskRepository.markOverdue(
                        StatusTask.PENDENTE, StatusTask.NAO_EXECUTADA, now.toLocalDate(), now);
        log.info("overdue updated={}", updated);
        return updated;
    }
}
