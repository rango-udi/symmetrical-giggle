package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolves and authorizes member, role, and all-member mentions in workspace chat messages. */
@Service
public class WorkspaceMentionService {
    private static final Pattern MENTION_PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9_])@(all|everyone|role:([A-Za-z0-9_-]+)|user:([A-Za-z0-9_-]+))\\b");

    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;

    public WorkspaceMentionService(JdbcTemplate jdbc, WorkspaceAuthorizationService authorization) {
        this.jdbc = jdbc;
        this.authorization = authorization;
    }

    @Transactional(readOnly = true)
    public Set<String> resolveRecipients(String conversationId, String senderId, String content) {
        if (content == null || content.isBlank()) {
            return Set.of();
        }
        String workspaceId;
        try {
            workspaceId = jdbc.queryForObject(
                    "SELECT id FROM workspaces WHERE conversation_id = ?",
                    String.class, conversationId);
        } catch (EmptyResultDataAccessException exception) {
            return Set.of();
        }
        authorization.requireMember(workspaceId, senderId);
        Matcher matcher = MENTION_PATTERN.matcher(content);
        Set<String> recipients = new LinkedHashSet<>();
        while (matcher.find()) {
            String token = matcher.group(1);
            if ("all".equals(token) || "everyone".equals(token)) {
                authorization.requirePermission(
                        workspaceId, senderId, WorkspacePermission.MENTION_EVERYONE);
                recipients.addAll(jdbc.queryForList("""
                        SELECT user_id FROM workspace_members
                        WHERE workspace_id = ? AND status = 'ACTIVE' AND user_id <> ?
                        """, String.class, workspaceId, senderId));
            } else if (matcher.group(2) != null) {
                authorization.requirePermission(
                        workspaceId, senderId, WorkspacePermission.MENTION_ROLES);
                String roleId = matcher.group(2);
                Integer roleExists = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM workspace_roles WHERE workspace_id = ? AND id = ?
                        """, Integer.class, workspaceId, roleId);
                if (roleExists == null || roleExists == 0) {
                    throw new NotFoundException("WORKSPACE_ROLE_NOT_FOUND", "Mentioned workspace role was not found.");
                }
                recipients.addAll(jdbc.queryForList("""
                        SELECT DISTINCT m.user_id
                        FROM workspace_members m
                        JOIN workspace_member_roles mr
                          ON mr.workspace_id = m.workspace_id AND mr.user_id = m.user_id
                        WHERE m.workspace_id = ? AND m.status = 'ACTIVE'
                          AND mr.role_id = ? AND m.user_id <> ?
                        """, String.class, workspaceId, roleId, senderId));
            } else {
                String userId = matcher.group(3);
                Integer memberExists = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM workspace_members
                        WHERE workspace_id = ? AND user_id = ? AND status = 'ACTIVE'
                        """, Integer.class, workspaceId, userId);
                if (memberExists == null || memberExists == 0) {
                    throw new NotFoundException("WORKSPACE_MEMBER_NOT_FOUND",
                            "Mentioned account is not an active workspace member.");
                }
                if (!senderId.equals(userId)) {
                    recipients.add(userId);
                }
            }
        }
        return recipients;
    }

    @Transactional(readOnly = true)
    public Set<String> resolveForWorkspace(String workspaceId, String actorId, String content) {
        authorization.requireMember(workspaceId, actorId);
        String conversationId = jdbc.queryForObject(
                "SELECT conversation_id FROM workspaces WHERE id = ?",
                String.class, workspaceId);
        return resolveRecipients(conversationId, actorId, content);
    }
}
