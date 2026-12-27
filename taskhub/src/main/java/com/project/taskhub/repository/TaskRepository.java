package com.project.taskhub.repository;

import com.project.taskhub.entity.Task;
import com.project.taskhub.entity.enums.StatusTask;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    boolean existsByTaskGroupId(Long id);

    @EntityGraph(attributePaths = {"taskGroup"})
    Page<Task> findAllByOwnerId(Long ownerId, Pageable pageable);

    @EntityGraph(attributePaths = {"taskGroup"})
    Optional<Task> findByIdAndOwnerId(Long id, Long ownerId);

    @EntityGraph(attributePaths = "taskGroup")
    Page<Task> findAllByOwnerIdAndStatus(Long ownerId, StatusTask status, Pageable pageable);

    @Modifying
    @Query(
            "update Task t set t.status = :newStatus, t.version = t.version + 1, t.updatedAt = :modified where t.owner is not null and t.status = :oldStatus and t.executionDate < :today")
    int markOverdue(
            @Param("oldStatus") StatusTask oldStatus,
            @Param("newStatus") StatusTask newStatus,
            @Param("today") LocalDate today,
            @Param("modified") LocalDateTime modified);
}
