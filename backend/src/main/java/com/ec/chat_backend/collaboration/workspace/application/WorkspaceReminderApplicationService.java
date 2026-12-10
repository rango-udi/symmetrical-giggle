package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.BadRequestException;
import com.ec.chat_backend.api.error.ForbiddenException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreateReminderRequest;
import com.ec.chat_backend.engagement.notification.application.service.NotificationApplicationService;
import com.ec.chat_backend.engagement.notification.domain.model.NotificationType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages scheduled workspace reminders and their notification delivery. */
@Service
public class WorkspaceReminderApplicationService {
    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;
    private final NotificationApplicationService notifications;

    public WorkspaceReminderApplicationService(
            JdbcTemplate jdbc,
            WorkspaceAuthorizationService authorization,
            NotificationApplicationService notifications) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.notifications = notifications;
    }

    @Transactional
    public Map<String, Object> createReminder(
            String workspaceId, String actorId, CreateReminderRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.CREATE_REMINDERS);
        if (request.remindAt() == null || !request.remindAt().isAfter(Instant.now())) {
            throw new BadRequestException("INVALID_REMINDER_TIME", "Reminder time must be in the future.");
        }
        String targetType = normalizeTargetType(request.targetType());
        validateTarget(workspaceId, targetType, request.targetId());
        String reminderId = newId();
        jdbc.update("""
                INSERT INTO workspace_reminders
                    (id, workspace_id, title, message, remind_at, target_type, target_id,
                     created_by_id, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', now())
                """, reminderId, workspaceId, request.title().trim(), request.message(),
                Timestamp.from(request.remindAt()), targetType, request.targetId(), actorId);
        audit(workspaceId, actorId, "REMINDER_CREATED", reminderId, request.title());
        return reminder(reminderId, workspaceId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listReminders(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        return jdbc.queryForList("""
                SELECT id, title, message, remind_at AS "remindAt",
                       target_type AS "targetType", target_id AS "targetId",
                       status, created_by_id AS "createdById", sent_at AS "sentAt"
                FROM workspace_reminders WHERE workspace_id = ?
                ORDER BY remind_at
                """, workspaceId);
    }

    @Transactional
    public void deleteReminder(String workspaceId, String actorId, String reminderId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> reminder = reminder(reminderId, workspaceId);
        if (!authorization.hasPermission(workspaceId, actorId, WorkspacePermission.MANAGE_REMINDERS)
                && !actorId.equals(reminder.get("createdById"))) {
            throw new ForbiddenException("REMINDER_MANAGEMENT_DENIED",
                    "Only the reminder creator or a reminder manager can cancel it.");
        }
        int changed = jdbc.update("""
                UPDATE workspace_reminders SET status = 'CANCELLED'
                WHERE id = ? AND workspace_id = ? AND status = 'PENDING'
                """, reminderId, workspaceId);
        if (changed == 0) {
            throw new NotFoundException("PENDING_REMINDER_NOT_FOUND", "Pending workspace reminder was not found.");
        }
        audit(workspaceId, actorId, "REMINDER_CANCELLED", reminderId, "Reminder cancelled");
    }

    /**
     * Claims due reminders with SKIP LOCKED and creates recipient notifications in the same
     * transaction, making delivery safe when more than one backend process is running.
     */
    @Transactional
    public int dispatchDueReminders() {
        List<Map<String, Object>> due = jdbc.queryForList("""
                WITH due AS (
                    SELECT id FROM workspace_reminders
                    WHERE status = 'PENDING' AND remind_at <= now()
                    ORDER BY remind_at
                    LIMIT 50
                    FOR UPDATE SKIP LOCKED
                )
                UPDATE workspace_reminders r
                SET status = 'SENT', sent_at = now()
                FROM due
                WHERE r.id = due.id
                RETURNING r.id, r.workspace_id AS "workspaceId", r.title, r.message,
                          r.target_type AS "targetType", r.target_id AS "targetId"
                """);
        for (Map<String, Object> reminder : due) {
            String workspaceId = (String) reminder.get("workspaceId");
            Set<String> recipients = resolveRecipients(workspaceId,
                    (String) reminder.get("targetType"), (String) reminder.get("targetId"));
            for (String recipientId : recipients) {
                notifications.createNotification(recipientId, NotificationType.WORKSPACE_REMINDER,
                        (String) reminder.get("title"),
                        reminder.get("message") == null ? "A workspace reminder is due."
                                : (String) reminder.get("message"),
                        null, Map.of("workspaceId", workspaceId, "reminderId", reminder.get("id").toString()));
            }
        }
        return due.size();
    }

    private Set<String> resolveRecipients(String workspaceId, String targetType, String targetId) {
        if ("USER".equals(targetType)) {
            Integer active = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM workspace_members
                    WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'
                    """, Integer.class, workspaceId, targetId);
            return active != null && active > 0 ? Set.of(targetId) : Set.of();
        }
        if ("ROLE".equals(targetType)) {
            return new LinkedHashSet<>(jdbc.queryForList("""
                    SELECT DISTINCT m.user_id
                    FROM workspace_members m
                    JOIN workspace_member_roles mr
                      ON mr.workspace_id = m.workspace_id AND mr.user_id = m.user_id
                    WHERE m.workspace_id = ? AND m.status = 'ACTIVE' AND mr.role_id = ?
                    """, String.class, workspaceId, targetId));
        }
        return new LinkedHashSet<>(jdbc.queryForList("""
                SELECT user_id FROM workspace_members
                WHERE workspace_id = ? AND status = 'ACTIVE'
                """, String.class, workspaceId));
    }

    private void validateTarget(String workspaceId, String type, String targetId) {
        if ("ALL_MEMBERS".equals(type)) {
            if (targetId != null && !targetId.isBlank()) {
                throw new BadRequestException("INVALID_REMINDER_TARGET", "ALL_MEMBERS does not accept an id.");
            }
            return;
        }
        String sql = "USER".equals(type)
                ? "SELECT COUNT(*) FROM workspace_members WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'"
                : "SELECT COUNT(*) FROM workspace_roles WHERE workspace_id = ? AND id = ?";
        Integer count = jdbc.queryForObject(sql, Integer.class, workspaceId, targetId);
        if (count == null || count == 0) {
            throw new NotFoundException("REMINDER_TARGET_NOT_FOUND", "Reminder target was not found in this workspace.");
        }
    }

    private String normalizeTargetType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase();
        if (!Set.of("USER", "ROLE", "ALL_MEMBERS").contains(type)) {
            throw new BadRequestException("INVALID_REMINDER_TARGET", "Reminder target must be USER, ROLE, or ALL_MEMBERS.");
        }
        return type;
    }

    private Map<String, Object> reminder(String id, String workspaceId) {
        try {
            return jdbc.queryForMap("""
                    SELECT id, workspace_id AS "workspaceId", title, message,
                           remind_at AS "remindAt", target_type AS "targetType",
                           target_id AS "targetId", status, created_by_id AS "createdById"
                    FROM workspace_reminders WHERE workspace_id = ? AND id = ?
                    """, workspaceId, id);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_REMINDER_NOT_FOUND", "Workspace reminder was not found.");
        }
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
