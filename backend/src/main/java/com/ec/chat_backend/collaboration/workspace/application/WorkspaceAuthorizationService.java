package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.ForbiddenException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import java.util.Collection;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Central authorization policy for workspace membership and custom-role permissions. */
@Service
public class WorkspaceAuthorizationService {
    private final JdbcTemplate jdbc;

    public WorkspaceAuthorizationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void requireMember(String workspaceId, String userId) {
        String ownerId = ownerId(workspaceId);
        if (ownerId.equals(userId)) {
            return;
        }
        Integer active = jdbc.queryForObject(
                "SELECT COUNT(*) FROM workspace_members WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'",
                Integer.class, workspaceId, userId);
        if (active == null || active == 0) {
            throw new ForbiddenException("WORKSPACE_MEMBERSHIP_REQUIRED",
                    "Active workspace membership is required.");
        }
    }

    public void requirePermission(String workspaceId, String userId, WorkspacePermission permission) {
        if (!hasPermission(workspaceId, userId, permission)) {
            throw new ForbiddenException("WORKSPACE_PERMISSION_DENIED",
                    "The account does not have the required workspace permission.");
        }
    }

    public boolean hasPermission(String workspaceId, String userId, WorkspacePermission permission) {
        String ownerId = ownerId(workspaceId);
        if (ownerId.equals(userId)) {
            return true;
        }
        Integer granted = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM workspace_members m
                JOIN workspace_member_roles mr
                  ON mr.workspace_id = m.workspace_id AND mr.user_id = m.user_id
                JOIN workspace_role_permissions rp ON rp.role_id = mr.role_id
                WHERE m.workspace_id = ? AND m.user_id = ? AND m.status = 'ACTIVE'
                  AND rp.permission = ?
                """,
                Integer.class, workspaceId, userId, permission.name());
        return granted != null && granted > 0;
    }

    public void requireCanGrant(String workspaceId, String actorId,
            Collection<WorkspacePermission> requestedPermissions) {
        if (ownerId(workspaceId).equals(actorId)) {
            return;
        }
        for (WorkspacePermission permission : requestedPermissions) {
            if (!hasPermission(workspaceId, actorId, permission)) {
                throw new ForbiddenException("WORKSPACE_PERMISSION_ESCALATION",
                        "A role cannot grant permissions the acting account does not hold.");
            }
        }
    }


    public boolean hasPermissionForConversation(
            String conversationId, String userId, WorkspacePermission permission) {
        try {
            String workspaceId = jdbc.queryForObject(
                    "SELECT id FROM workspaces WHERE conversation_id = ?",
                    String.class, conversationId);
            return hasPermission(workspaceId, userId, permission);
        } catch (EmptyResultDataAccessException exception) {
            return false;
        }
    }

    public String ownerId(String workspaceId) {
        try {
            return jdbc.queryForObject(
                    "SELECT owner_id FROM workspaces WHERE id = ?",
                    String.class, workspaceId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found.");
        }
    }
}
