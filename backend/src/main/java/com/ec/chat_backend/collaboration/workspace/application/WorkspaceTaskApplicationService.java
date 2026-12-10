package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.BadRequestException;
import com.ec.chat_backend.api.error.ConflictException;
import com.ec.chat_backend.api.error.ForbiddenException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.AssignmentTarget;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.ChecklistItemRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.ChecklistItemUpdateRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreateTaskRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.TaskNoteRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.TaskRelationRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.UpdateTaskRequest;
import com.ec.chat_backend.engagement.notification.application.service.NotificationApplicationService;
import com.ec.chat_backend.engagement.notification.domain.model.NotificationType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages workspace tasks, assignments, checklists, notes, and task relationships. */
@Service
public class WorkspaceTaskApplicationService {
    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;
    private final NotificationApplicationService notifications;

    public WorkspaceTaskApplicationService(
            JdbcTemplate jdbc,
            WorkspaceAuthorizationService authorization,
            NotificationApplicationService notifications) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.notifications = notifications;
    }

    @Transactional
    public Map<String, Object> createTask(String workspaceId, String actorId, CreateTaskRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.CREATE_TASKS);
        validateDates(request.startsAt(), request.dueAt());
        String taskId = newId();
        jdbc.update("""
                INSERT INTO workspace_tasks
                    (id, workspace_id, title, description, status, priority, starts_at, due_at,
                     work_minutes, created_by_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'OPEN', 'NORMAL', ?, ?, ?, ?, now(), now())
                """, taskId, workspaceId, request.title().trim(), request.description(),
                timestamp(request.startsAt()), timestamp(request.dueAt()), request.workMinutes(), actorId);
        replaceAssigneesInternal(workspaceId, taskId, request.assignees());
        audit(workspaceId, actorId, "TASK_CREATED", taskId, request.title());
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listTasks(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        List<Map<String, Object>> tasks = jdbc.queryForList("""
                SELECT id, title, description, status, priority, starts_at AS "startsAt",
                       due_at AS "dueAt", work_minutes AS "workMinutes",
                       created_by_id AS "createdById", created_at AS "createdAt",
                       updated_at AS "updatedAt"
                FROM workspace_tasks WHERE workspace_id = ?
                ORDER BY CASE status WHEN 'OPEN' THEN 0 WHEN 'IN_PROGRESS' THEN 1
                                     WHEN 'BLOCKED' THEN 2 WHEN 'COMPLETED' THEN 3 ELSE 4 END,
                         due_at NULLS LAST, created_at DESC
                """, workspaceId);
        for (Map<String, Object> task : tasks) {
            task.put("assignees", assignees((String) task.get("id")));
            task.put("checklistSummary", checklistSummary((String) task.get("id")));
        }
        return tasks;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTask(String workspaceId, String actorId, String taskId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public Map<String, Object> updateTask(
            String workspaceId, String actorId, String taskId, UpdateTaskRequest request) {
        requireTaskManager(workspaceId, actorId, taskId);
        Map<String, Object> currentTask = requireTask(workspaceId, taskId);
        Instant effectiveStart = request.startsAt() != null
                ? request.startsAt() : toInstant(currentTask.get("startsAt"));
        Instant effectiveDue = request.dueAt() != null
                ? request.dueAt() : toInstant(currentTask.get("dueAt"));
        validateDates(effectiveStart, effectiveDue);
        String status = normalizeChoice(request.status(), Set.of(
                "OPEN", "IN_PROGRESS", "BLOCKED", "COMPLETED", "CANCELLED"), "task status");
        String priority = normalizeChoice(request.priority(), Set.of(
                "LOW", "NORMAL", "HIGH", "URGENT"), "task priority");
        jdbc.update("""
                UPDATE workspace_tasks SET
                    title = COALESCE(?, title),
                    description = COALESCE(?, description),
                    status = COALESCE(?, status),
                    priority = COALESCE(?, priority),
                    starts_at = COALESCE(?, starts_at),
                    due_at = COALESCE(?, due_at),
                    work_minutes = COALESCE(?, work_minutes),
                    completed_at = CASE WHEN ? = 'COMPLETED' THEN COALESCE(completed_at, now())
                                        WHEN ? IS NOT NULL THEN NULL ELSE completed_at END,
                    updated_at = now()
                WHERE id = ? AND workspace_id = ?
                """, blankToNull(request.title()), request.description(), status, priority,
                timestamp(request.startsAt()), timestamp(request.dueAt()), request.workMinutes(),
                status, status, taskId, workspaceId);
        audit(workspaceId, actorId, "TASK_UPDATED", taskId, "Task updated");
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public void deleteTask(String workspaceId, String actorId, String taskId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_TASKS);
        requireTask(workspaceId, taskId);
        jdbc.update("DELETE FROM workspace_tasks WHERE id = ? AND workspace_id = ?", taskId, workspaceId);
        audit(workspaceId, actorId, "TASK_DELETED", taskId, "Task deleted");
    }

    @Transactional
    public Map<String, Object> replaceAssignees(
            String workspaceId, String actorId, String taskId, List<AssignmentTarget> targets) {
        requireTaskManager(workspaceId, actorId, taskId);
        replaceAssigneesInternal(workspaceId, taskId, targets);
        audit(workspaceId, actorId, "TASK_ASSIGNEES_UPDATED", taskId, "Assignees replaced");
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public Map<String, Object> addChecklistItem(
            String workspaceId, String actorId, String taskId, ChecklistItemRequest request) {
        requireTaskManager(workspaceId, actorId, taskId);
        String itemId = newId();
        jdbc.update("""
                INSERT INTO workspace_task_checklist_items
                    (id, task_id, title, position, completed, created_at)
                VALUES (?, ?, ?, ?, false, now())
                """, itemId, taskId, request.title().trim(), request.position());
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public Map<String, Object> updateChecklistItem(
            String workspaceId, String actorId, String taskId, String itemId,
            ChecklistItemUpdateRequest request) {
        requireTaskManager(workspaceId, actorId, taskId);
        int changed = jdbc.update("""
                UPDATE workspace_task_checklist_items
                SET completed = ?, completed_by_id = ?, completed_at = ?, updated_at = now()
                WHERE id = ? AND task_id = ?
                """, request.completed(), request.completed() ? actorId : null,
                request.completed() ? Timestamp.from(Instant.now()) : null, itemId, taskId);
        if (changed == 0) {
            throw new NotFoundException("TASK_CHECKLIST_ITEM_NOT_FOUND", "Task checklist item was not found.");
        }
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public Map<String, Object> addTaskNote(
            String workspaceId, String actorId, String taskId, TaskNoteRequest request) {
        authorization.requireMember(workspaceId, actorId);
        requireTask(workspaceId, taskId);
        jdbc.update("""
                INSERT INTO workspace_task_notes (id, task_id, author_id, content, created_at)
                VALUES (?, ?, ?, ?, now())
                """, newId(), taskId, actorId, request.content());
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public Map<String, Object> addTaskRelation(
            String workspaceId, String actorId, String taskId, TaskRelationRequest request) {
        requireTaskManager(workspaceId, actorId, taskId);
        requireTask(workspaceId, request.relatedTaskId());
        if (taskId.equals(request.relatedTaskId())) {
            throw new BadRequestException("INVALID_TASK_RELATION", "A task cannot be related to itself.");
        }
        String relationType = normalizeChoice(request.relationType(),
                Set.of("RELATED", "DEPENDS_ON"), "task relation type");
        if ("DEPENDS_ON".equals(relationType) && createsDependencyCycle(taskId, request.relatedTaskId())) {
            throw new ConflictException("TASK_DEPENDENCY_CYCLE", "The dependency would create a task cycle.");
        }
        String relationId = newId();
        jdbc.update("""
                INSERT INTO workspace_task_relations
                    (id, task_id, related_task_id, relation_type, created_by_id, created_at)
                VALUES (?, ?, ?, ?, ?, now())
                ON CONFLICT (task_id, related_task_id, relation_type) DO NOTHING
                """, relationId, taskId, request.relatedTaskId(), relationType, actorId);
        audit(workspaceId, actorId, "TASK_RELATION_CREATED", taskId,
                relationType + ":" + request.relatedTaskId());
        return taskDetail(workspaceId, actorId, taskId);
    }

    @Transactional
    public void deleteTaskRelation(
            String workspaceId, String actorId, String taskId, String relationId) {
        requireTaskManager(workspaceId, actorId, taskId);
        int changed = jdbc.update("""
                DELETE FROM workspace_task_relations
                WHERE id = ? AND task_id = ?
                """, relationId, taskId);
        if (changed == 0) {
            throw new NotFoundException("TASK_RELATION_NOT_FOUND", "Task relation was not found.");
        }
    }

    private void replaceAssigneesInternal(
            String workspaceId, String taskId, List<AssignmentTarget> targets) {
        jdbc.update("DELETE FROM workspace_task_assignees WHERE task_id = ?", taskId);
        if (targets == null || targets.isEmpty()) {
            return;
        }
        Set<String> recipients = new LinkedHashSet<>();
        for (AssignmentTarget target : targets) {
            String type = normalizeChoice(target.type(), Set.of("USER", "ROLE", "ALL_MEMBERS"),
                    "assignee type");
            String targetId = target.id();
            if ("ALL_MEMBERS".equals(type)) {
                if (targetId != null && !targetId.isBlank()) {
                    throw new BadRequestException("INVALID_TASK_ASSIGNEE", "ALL_MEMBERS does not accept an id.");
                }
                jdbc.update("""
                        INSERT INTO workspace_task_assignees (id, task_id, assignee_type, assignee_id)
                        VALUES (?, ?, 'ALL_MEMBERS', NULL)
                        """, newId(), taskId);
                recipients.addAll(jdbc.queryForList("""
                        SELECT user_id FROM workspace_members
                        WHERE workspace_id = ? AND status = 'ACTIVE'
                        """, String.class, workspaceId));
            } else if ("USER".equals(type)) {
                requireActiveMember(workspaceId, targetId);
                jdbc.update("""
                        INSERT INTO workspace_task_assignees (id, task_id, assignee_type, assignee_id)
                        VALUES (?, ?, 'USER', ?)
                        """, newId(), taskId, targetId);
                recipients.add(targetId);
            } else {
                Integer roleCount = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM workspace_roles WHERE workspace_id = ? AND id = ?
                        """, Integer.class, workspaceId, targetId);
                if (roleCount == null || roleCount == 0) {
                    throw new NotFoundException("WORKSPACE_ROLE_NOT_FOUND", "Workspace role was not found.");
                }
                jdbc.update("""
                        INSERT INTO workspace_task_assignees (id, task_id, assignee_type, assignee_id)
                        VALUES (?, ?, 'ROLE', ?)
                        """, newId(), taskId, targetId);
                recipients.addAll(jdbc.queryForList("""
                        SELECT DISTINCT m.user_id
                        FROM workspace_members m
                        JOIN workspace_member_roles mr
                          ON mr.workspace_id = m.workspace_id AND mr.user_id = m.user_id
                        WHERE m.workspace_id = ? AND m.status = 'ACTIVE' AND mr.role_id = ?
                        """, String.class, workspaceId, targetId));
            }
        }
        Map<String, Object> task = requireTask(workspaceId, taskId);
        for (String recipientId : recipients) {
            notifications.createNotification(recipientId, NotificationType.WORKSPACE_TASK_ASSIGNED,
                    "Workspace task assigned", "You have been assigned to " + task.get("title") + ".",
                    null, Map.of("workspaceId", workspaceId, "taskId", taskId));
        }
    }

    private Map<String, Object> taskDetail(String workspaceId, String actorId, String taskId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> task = requireTask(workspaceId, taskId);
        task.put("assignees", assignees(taskId));
        task.put("checklist", jdbc.queryForList("""
                SELECT id, title, position, completed, completed_by_id AS "completedById",
                       completed_at AS "completedAt"
                FROM workspace_task_checklist_items WHERE task_id = ?
                ORDER BY position, created_at
                """, taskId));
        task.put("notes", jdbc.queryForList("""
                SELECT n.id, n.author_id AS "authorId", u.display_name AS "authorName",
                       n.content, n.created_at AS "createdAt"
                FROM workspace_task_notes n
                JOIN user_accounts u ON u.id = n.author_id
                WHERE n.task_id = ? ORDER BY n.created_at
                """, taskId));
        task.put("relations", jdbc.queryForList("""
                SELECT id, related_task_id AS "relatedTaskId", relation_type AS "relationType"
                FROM workspace_task_relations WHERE task_id = ?
                ORDER BY created_at
                """, taskId));
        return task;
    }

    private Map<String, Object> requireTask(String workspaceId, String taskId) {
        try {
            return jdbc.queryForMap("""
                    SELECT id, workspace_id AS "workspaceId", title, description, status, priority,
                           starts_at AS "startsAt", due_at AS "dueAt", work_minutes AS "workMinutes",
                           created_by_id AS "createdById", created_at AS "createdAt",
                           updated_at AS "updatedAt", completed_at AS "completedAt"
                    FROM workspace_tasks WHERE workspace_id = ? AND id = ?
                    """, workspaceId, taskId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_TASK_NOT_FOUND", "Workspace task was not found.");
        }
    }

    private List<Map<String, Object>> assignees(String taskId) {
        return jdbc.queryForList("""
                SELECT assignee_type AS "type", assignee_id AS "id"
                FROM workspace_task_assignees WHERE task_id = ?
                ORDER BY assignee_type, assignee_id
                """, taskId);
    }

    private Map<String, Object> checklistSummary(String taskId) {
        return jdbc.queryForMap("""
                SELECT COUNT(*) AS total,
                       COUNT(*) FILTER (WHERE completed = true) AS completed
                FROM workspace_task_checklist_items WHERE task_id = ?
                """, taskId);
    }

    private void requireTaskManager(String workspaceId, String actorId, String taskId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> task = requireTask(workspaceId, taskId);
        if (!authorization.hasPermission(workspaceId, actorId, WorkspacePermission.MANAGE_TASKS)
                && !actorId.equals(task.get("createdById"))) {
            throw new ForbiddenException("WORKSPACE_TASK_MANAGEMENT_DENIED",
                    "Only the task creator or a task manager can modify this task.");
        }
    }

    private void requireActiveMember(String workspaceId, String userId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM workspace_members
                WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'
                """, Integer.class, workspaceId, userId);
        if (count == null || count == 0) {
            throw new NotFoundException("WORKSPACE_MEMBER_NOT_FOUND", "Active workspace member was not found.");
        }
    }

    private boolean createsDependencyCycle(String taskId, String dependencyId) {
        Integer count = jdbc.queryForObject("""
                WITH RECURSIVE dependency_path(task_id) AS (
                    SELECT related_task_id FROM workspace_task_relations
                    WHERE task_id = ? AND relation_type = 'DEPENDS_ON'
                    UNION
                    SELECT r.related_task_id FROM workspace_task_relations r
                    JOIN dependency_path p ON r.task_id = p.task_id
                    WHERE r.relation_type = 'DEPENDS_ON'
                )
                SELECT COUNT(*) FROM dependency_path WHERE task_id = ?
                """, Integer.class, dependencyId, taskId);
        return count != null && count > 0;
    }

    private void validateDates(Instant startsAt, Instant dueAt) {
        if (startsAt != null && dueAt != null && dueAt.isBefore(startsAt)) {
            throw new BadRequestException("INVALID_TASK_SCHEDULE", "Task due date must not precede its start date.");
        }
    }

    private String normalizeChoice(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw new BadRequestException("INVALID_" + field.toUpperCase().replace(' ', '_'),
                    "Unsupported " + field + ".");
        }
        return normalized;
    }


    private Instant toInstant(Object value) {
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof java.time.OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant();
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return null;
    }

    private Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void audit(String workspaceId, String actorId, String action, String targetId, String details) {
        jdbc.update("""
                INSERT INTO workspace_audit_events (id, workspace_id, actor_id, action, target_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, now())
                """, newId(), workspaceId, actorId, action, targetId, details);
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
