package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.BadRequestException;
import com.ec.chat_backend.api.error.ConflictException;
import com.ec.chat_backend.api.error.ForbiddenException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreateInviteLinkRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreateRoleRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreateWorkspaceRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.UpdateRoleRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.UpdateWorkspaceRequest;
import com.ec.chat_backend.communication.conversation.application.service.WorkspaceConversationService;
import com.ec.chat_backend.communication.conversation.domain.model.Conversation;
import com.ec.chat_backend.engagement.notification.application.service.NotificationApplicationService;
import com.ec.chat_backend.engagement.notification.domain.model.NotificationType;
import com.ec.chat_backend.identity.user.domain.repository.UserAccountRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates workspace lifecycle, member moderation, invitations, settings, and custom roles. */
@Service
public class WorkspaceApplicationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<WorkspacePermission> MEMBER_PERMISSIONS = EnumSet.of(
            WorkspacePermission.VIEW_WORKSPACE,
            WorkspacePermission.SEND_MESSAGES,
            WorkspacePermission.CREATE_TASKS,
            WorkspacePermission.VOTE_POLLS);

    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;
    private final WorkspaceConversationService conversationService;
    private final UserAccountRepository userAccountRepository;
    private final NotificationApplicationService notifications;

    public WorkspaceApplicationService(
            JdbcTemplate jdbc,
            WorkspaceAuthorizationService authorization,
            WorkspaceConversationService conversationService,
            UserAccountRepository userAccountRepository,
            NotificationApplicationService notifications) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.conversationService = conversationService;
        this.userAccountRepository = userAccountRepository;
        this.notifications = notifications;
    }

    @Transactional
    public Map<String, Object> createWorkspace(String actorId, CreateWorkspaceRequest request) {
        if (userAccountRepository.findById(actorId).isEmpty()) {
            throw new NotFoundException("ACCOUNT_NOT_FOUND", "Authenticated account was not found.");
        }
        String workspaceId = newId();
        String workspaceName = request.name().trim();
        Conversation chat = conversationService.createWorkspaceConversation(
                workspaceName, request.description(), request.avatarUrl(), actorId);
        jdbc.update("""
                INSERT INTO workspaces
                    (id, name, description, avatar_url, cover_url, rules, contact_info,
                     chat_wallpaper_url, owner_id, conversation_id, require_member_approval,
                     created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now(), now())
                """,
                workspaceId, workspaceName, request.description(), request.avatarUrl(),
                request.coverUrl(), request.rules(), request.contactInfo(), request.chatWallpaperUrl(),
                actorId, chat.getId(), request.requireMemberApproval());
        jdbc.update("""
                INSERT INTO workspace_members
                    (id, workspace_id, user_id, status, invited_by_id, joined_at, created_at, updated_at)
                VALUES (?, ?, ?, 'ACTIVE', ?, now(), now(), now())
                """, newId(), workspaceId, actorId, actorId);

        String ownerRole = createSystemRole(workspaceId, "Owner", "#D4AF37", 100,
                EnumSet.allOf(WorkspacePermission.class), actorId);
        createSystemRole(workspaceId, "Admin", "#5865F2", 80,
                withoutOwnerOnlyPermissions(), actorId);
        createSystemRole(workspaceId, "Member", "#99AAB5", 10, MEMBER_PERMISSIONS, actorId);
        assignRoleRow(workspaceId, actorId, ownerRole);
        conversationService.updateWorkspaceMetadata(chat.getId(), workspaceName, request.description(),
                request.avatarUrl(), request.chatWallpaperUrl());
        audit(workspaceId, actorId, "WORKSPACE_CREATED", workspaceId, workspaceName);
        return getWorkspace(workspaceId, actorId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listWorkspaces(String actorId) {
        return jdbc.queryForList("""
                SELECT w.id, w.name, w.description, w.avatar_url AS "avatarUrl",
                       w.cover_url AS "coverUrl", w.owner_id AS "ownerId",
                       w.conversation_id AS "conversationId", w.created_at AS "createdAt",
                       (SELECT COUNT(*) FROM workspace_members m
                        WHERE m.workspace_id = w.id AND m.status = 'ACTIVE') AS "memberCount"
                FROM workspaces w
                JOIN workspace_members m ON m.workspace_id = w.id
                WHERE m.user_id = ? AND m.status = 'ACTIVE'
                ORDER BY w.updated_at DESC
                """, actorId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWorkspace(String workspaceId, String actorId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> result = workspaceRow(workspaceId);
        result.put("memberCount", jdbc.queryForObject(
                "SELECT COUNT(*) FROM workspace_members WHERE workspace_id = ? AND status = 'ACTIVE'",
                Integer.class, workspaceId));
        result.put("administrators", jdbc.queryForList("""
                SELECT DISTINCT u.id AS "userId", u.display_name AS "displayName",
                       u.username, u.avatar_url AS "avatarUrl"
                FROM workspace_members m
                JOIN user_accounts u ON u.id = m.user_id
                JOIN workspace_member_roles mr
                  ON mr.workspace_id = m.workspace_id AND mr.user_id = m.user_id
                JOIN workspace_role_permissions rp ON rp.role_id = mr.role_id
                WHERE m.workspace_id = ? AND m.status = 'ACTIVE'
                  AND rp.permission = 'MANAGE_WORKSPACE'
                ORDER BY u.display_name
                """, workspaceId));
        return result;
    }

    @Transactional
    public Map<String, Object> updateWorkspace(
            String workspaceId, String actorId, UpdateWorkspaceRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_WORKSPACE);
        jdbc.update("""
                UPDATE workspaces SET
                    name = COALESCE(?, name),
                    description = COALESCE(?, description),
                    avatar_url = COALESCE(?, avatar_url),
                    cover_url = COALESCE(?, cover_url),
                    rules = COALESCE(?, rules),
                    contact_info = COALESCE(?, contact_info),
                    chat_wallpaper_url = COALESCE(?, chat_wallpaper_url),
                    require_member_approval = COALESCE(?, require_member_approval),
                    updated_at = now()
                WHERE id = ?
                """,
                blankToNull(request.name()), request.description(), request.avatarUrl(),
                request.coverUrl(), request.rules(), request.contactInfo(), request.chatWallpaperUrl(),
                request.requireMemberApproval(), workspaceId);
        Map<String, Object> updatedWorkspace = workspaceRow(workspaceId);
        conversationService.updateWorkspaceMetadata(
                (String) updatedWorkspace.get("conversationId"),
                (String) updatedWorkspace.get("name"),
                (String) updatedWorkspace.get("description"),
                (String) updatedWorkspace.get("avatarUrl"),
                (String) updatedWorkspace.get("chatWallpaperUrl"));
        audit(workspaceId, actorId, "WORKSPACE_SETTINGS_UPDATED", workspaceId, "Workspace settings updated");
        return getWorkspace(workspaceId, actorId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listMembers(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        List<Map<String, Object>> members = jdbc.queryForList("""
                SELECT m.user_id AS "userId", u.display_name AS "displayName",
                       u.username, u.avatar_url AS "avatarUrl", m.status,
                       m.joined_at AS "joinedAt", m.created_at AS "createdAt"
                FROM workspace_members m
                JOIN user_accounts u ON u.id = m.user_id
                WHERE m.workspace_id = ?
                ORDER BY CASE m.status WHEN 'ACTIVE' THEN 0 WHEN 'PENDING' THEN 1 ELSE 2 END,
                         u.display_name
                """, workspaceId);
        for (Map<String, Object> member : members) {
            member.put("roles", jdbc.queryForList("""
                    SELECT r.id, r.name, r.color, r.position
                    FROM workspace_member_roles mr
                    JOIN workspace_roles r ON r.id = mr.role_id
                    WHERE mr.workspace_id = ? AND mr.user_id = ?
                    ORDER BY r.position DESC, r.name
                    """, workspaceId, member.get("userId")));
        }
        return members;
    }

    @Transactional
    public Map<String, Object> inviteMember(String workspaceId, String actorId, String targetUserId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.INVITE_MEMBERS);
        if (actorId.equals(targetUserId)) {
            throw new BadRequestException("CANNOT_INVITE_SELF", "An account cannot invite itself.");
        }
        if (userAccountRepository.findById(targetUserId).isEmpty()) {
            throw new NotFoundException("ACCOUNT_NOT_FOUND", "Target account was not found.");
        }
        ensureNotBanned(workspaceId, targetUserId);
        try {
            String existingStatus = jdbc.queryForObject("""
                    SELECT status FROM workspace_members WHERE workspace_id = ? AND user_id = ?
                    """, String.class, workspaceId, targetUserId);
            if ("ACTIVE".equals(existingStatus) || "PENDING".equals(existingStatus)) {
                throw new ConflictException("WORKSPACE_MEMBERSHIP_EXISTS",
                        "The account is already an active member or has a pending membership.");
            }
        } catch (EmptyResultDataAccessException ignored) {
            // A first-time member has no existing membership row.
        }
        Map<String, Object> workspace = workspaceRow(workspaceId);
        boolean approvalRequired = Boolean.TRUE.equals(workspace.get("requireMemberApproval"));
        String status = approvalRequired ? "PENDING" : "ACTIVE";
        upsertMembership(workspaceId, targetUserId, actorId, status);
        assignDefaultMemberRole(workspaceId, targetUserId);
        if (!approvalRequired) {
            conversationService.addMember((String) workspace.get("conversationId"), targetUserId);
        }
        notifications.createNotification(targetUserId, NotificationType.WORKSPACE_INVITATION,
                "Workspace invitation", "You have been invited to " + workspace.get("name") + ".",
                null, Map.of("workspaceId", workspaceId, "status", status));
        audit(workspaceId, actorId, "MEMBER_INVITED", targetUserId, status);
        return membership(workspaceId, targetUserId);
    }

    @Transactional
    public Map<String, Object> approveMember(String workspaceId, String actorId, String targetUserId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.APPROVE_MEMBERS);
        int changed = jdbc.update("""
                UPDATE workspace_members
                SET status = 'ACTIVE', approved_by_id = ?, joined_at = COALESCE(joined_at, now()), updated_at = now()
                WHERE workspace_id = ? AND user_id = ? AND status = 'PENDING'
                """, actorId, workspaceId, targetUserId);
        if (changed == 0) {
            throw new ConflictException("MEMBERSHIP_NOT_PENDING", "The membership is not awaiting approval.");
        }
        Map<String, Object> workspace = workspaceRow(workspaceId);
        conversationService.addMember((String) workspace.get("conversationId"), targetUserId);
        notifications.createNotification(targetUserId, NotificationType.WORKSPACE_MEMBER_APPROVAL,
                "Workspace membership approved", "Your membership in " + workspace.get("name") + " was approved.",
                null, Map.of("workspaceId", workspaceId));
        audit(workspaceId, actorId, "MEMBER_APPROVED", targetUserId, "Membership approved");
        return membership(workspaceId, targetUserId);
    }


    @Transactional
    public void rejectMember(String workspaceId, String actorId, String targetUserId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.APPROVE_MEMBERS);
        int changed = jdbc.update("""
                UPDATE workspace_members SET status = 'LEFT', updated_at = now()
                WHERE workspace_id = ? AND user_id = ? AND status = 'PENDING'
                """, workspaceId, targetUserId);
        if (changed == 0) {
            throw new ConflictException("MEMBERSHIP_NOT_PENDING", "The membership is not awaiting approval.");
        }
        notifications.createNotification(targetUserId, NotificationType.WORKSPACE_MEMBER_REJECTED,
                "Workspace membership declined", "Your request to join the workspace was declined.",
                null, Map.of("workspaceId", workspaceId));
        audit(workspaceId, actorId, "MEMBER_REJECTED", targetUserId, "Membership request declined");
    }

    @Transactional
    public void removeMember(String workspaceId, String actorId, String targetUserId) {
        if (!actorId.equals(targetUserId)) {
            authorization.requirePermission(workspaceId, actorId, WorkspacePermission.KICK_MEMBERS);
        } else {
            authorization.requireMember(workspaceId, actorId);
        }
        if (authorization.ownerId(workspaceId).equals(targetUserId)) {
            throw new ForbiddenException("WORKSPACE_OWNER_PROTECTED", "The workspace owner cannot be removed.");
        }
        int changed = jdbc.update("""
                UPDATE workspace_members SET status = 'LEFT', updated_at = now()
                WHERE workspace_id = ? AND user_id = ? AND status IN ('ACTIVE', 'PENDING', 'SUSPENDED')
                """, workspaceId, targetUserId);
        if (changed == 0) {
            throw new NotFoundException("WORKSPACE_MEMBER_NOT_FOUND", "Workspace member was not found.");
        }
        String conversationId = (String) workspaceRow(workspaceId).get("conversationId");
        conversationService.removeMember(conversationId, targetUserId);
        audit(workspaceId, actorId, actorId.equals(targetUserId) ? "MEMBER_LEFT" : "MEMBER_REMOVED",
                targetUserId, "Membership ended");
    }

    @Transactional
    public void banMember(String workspaceId, String actorId, String targetUserId, String reason, Instant expiresAt) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.BAN_MEMBERS);
        if (actorId.equals(targetUserId)) {
            throw new BadRequestException("CANNOT_BAN_SELF", "An account cannot ban itself.");
        }
        if (authorization.ownerId(workspaceId).equals(targetUserId)) {
            throw new ForbiddenException("WORKSPACE_OWNER_PROTECTED", "The workspace owner cannot be banned.");
        }
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new BadRequestException("INVALID_BAN_EXPIRY", "Ban expiry must be in the future.");
        }
        if (userAccountRepository.findById(targetUserId).isEmpty()) {
            throw new NotFoundException("ACCOUNT_NOT_FOUND", "Target account was not found.");
        }
        jdbc.update("""
                INSERT INTO workspace_bans (id, workspace_id, user_id, banned_by_id, reason, expires_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, now())
                ON CONFLICT (workspace_id, user_id)
                DO UPDATE SET banned_by_id = EXCLUDED.banned_by_id, reason = EXCLUDED.reason,
                              expires_at = EXCLUDED.expires_at, revoked_at = NULL, created_at = now()
                """, newId(), workspaceId, targetUserId, actorId, reason,
                expiresAt == null ? null : Timestamp.from(expiresAt));
        jdbc.update("""
                UPDATE workspace_members SET status = 'BANNED', updated_at = now()
                WHERE workspace_id = ? AND user_id = ?
                """, workspaceId, targetUserId);
        String conversationId = (String) workspaceRow(workspaceId).get("conversationId");
        conversationService.removeMember(conversationId, targetUserId);
        audit(workspaceId, actorId, "MEMBER_BANNED", targetUserId, reason);
    }

    @Transactional
    public void unbanMember(String workspaceId, String actorId, String targetUserId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.BAN_MEMBERS);
        int changed = jdbc.update("""
                UPDATE workspace_bans SET revoked_at = now()
                WHERE workspace_id = ? AND user_id = ? AND revoked_at IS NULL
                """, workspaceId, targetUserId);
        if (changed == 0) {
            throw new NotFoundException("WORKSPACE_BAN_NOT_FOUND", "Active workspace ban was not found.");
        }
        jdbc.update("""
                UPDATE workspace_members SET status = 'LEFT', updated_at = now()
                WHERE workspace_id = ? AND user_id = ? AND status = 'BANNED'
                """, workspaceId, targetUserId);
        audit(workspaceId, actorId, "MEMBER_UNBANNED", targetUserId, "Ban revoked");
    }

    @Transactional
    public Map<String, Object> createInviteLink(
            String workspaceId, String actorId, CreateInviteLinkRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_INVITES);
        if (request.maxUses() < 1) {
            throw new BadRequestException("INVALID_INVITE_LIMIT", "Invite link maxUses must be positive.");
        }
        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new BadRequestException("INVALID_INVITE_EXPIRY", "Invite link expiry must be in the future.");
        }
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        String inviteId = newId();
        Map<String, Object> workspace = workspaceRow(workspaceId);
        boolean requireApproval = request.requireApproval() == null
                ? Boolean.TRUE.equals(workspace.get("requireMemberApproval"))
                : request.requireApproval();
        jdbc.update("""
                INSERT INTO workspace_invite_links
                    (id, workspace_id, token_hash, created_by_id, max_uses, use_count,
                     expires_at, require_approval, created_at)
                VALUES (?, ?, ?, ?, ?, 0, ?, ?, now())
                """, inviteId, workspaceId, sha256(token), actorId, request.maxUses(),
                request.expiresAt() == null ? null : Timestamp.from(request.expiresAt()), requireApproval);
        audit(workspaceId, actorId, "INVITE_LINK_CREATED", inviteId, "Invite link created");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", inviteId);
        result.put("token", token);
        result.put("joinPath", "/api/v1/workspaces/join/" + token);
        result.put("maxUses", request.maxUses());
        result.put("expiresAt", request.expiresAt());
        result.put("requireApproval", requireApproval);
        return result;
    }

    @Transactional
    public Map<String, Object> joinByInvite(String actorId, String token) {
        if (token == null || token.isBlank()) {
            throw new BadRequestException("INVALID_INVITE_TOKEN", "Invite token is required.");
        }
        Map<String, Object> invite;
        try {
            invite = jdbc.queryForMap("""
                    SELECT id, workspace_id AS "workspaceId", max_uses AS "maxUses",
                           use_count AS "useCount", expires_at AS "expiresAt",
                           require_approval AS "requireApproval"
                    FROM workspace_invite_links
                    WHERE token_hash = ? AND revoked_at IS NULL
                      AND (expires_at IS NULL OR expires_at > now())
                    FOR UPDATE
                    """, sha256(token));
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_INVITE_NOT_FOUND", "Invite link was not found.");
        }
        int uses = ((Number) invite.get("useCount")).intValue();
        int maxUses = ((Number) invite.get("maxUses")).intValue();
        if (uses >= maxUses) {
            throw new ConflictException("WORKSPACE_INVITE_EXHAUSTED", "Invite link has reached its use limit.");
        }
        String workspaceId = (String) invite.get("workspaceId");
        ensureNotBanned(workspaceId, actorId);
        try {
            String existingStatus = jdbc.queryForObject("""
                    SELECT status FROM workspace_members WHERE workspace_id = ? AND user_id = ?
                    """, String.class, workspaceId, actorId);
            if ("ACTIVE".equals(existingStatus) || "PENDING".equals(existingStatus)) {
                return membership(workspaceId, actorId);
            }
        } catch (EmptyResultDataAccessException ignored) {
            // A first-time join has no existing membership row.
        }
        String status = Boolean.TRUE.equals(invite.get("requireApproval")) ? "PENDING" : "ACTIVE";
        upsertMembership(workspaceId, actorId, null, status);
        assignDefaultMemberRole(workspaceId, actorId);
        jdbc.update("UPDATE workspace_invite_links SET use_count = use_count + 1 WHERE id = ?",
                invite.get("id"));
        if ("ACTIVE".equals(status)) {
            String conversationId = (String) workspaceRow(workspaceId).get("conversationId");
            conversationService.addMember(conversationId, actorId);
        }
        audit(workspaceId, actorId, "INVITE_LINK_REDEEMED", (String) invite.get("id"), status);
        return membership(workspaceId, actorId);
    }


    @Transactional(readOnly = true)
    public List<Map<String, Object>> listBans(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.BAN_MEMBERS);
        return jdbc.queryForList("""
                SELECT b.user_id AS "userId", u.display_name AS "displayName",
                       b.banned_by_id AS "bannedById", b.reason,
                       b.expires_at AS "expiresAt", b.created_at AS "createdAt",
                       b.revoked_at AS "revokedAt"
                FROM workspace_bans b
                JOIN user_accounts u ON u.id = b.user_id
                WHERE b.workspace_id = ? AND b.revoked_at IS NULL
                  AND (b.expires_at IS NULL OR b.expires_at > now())
                ORDER BY b.created_at DESC
                """, workspaceId);
    }


    @Transactional(readOnly = true)
    public List<Map<String, Object>> listInviteLinks(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_INVITES);
        return jdbc.queryForList("""
                SELECT id, max_uses AS "maxUses", use_count AS "useCount",
                       expires_at AS "expiresAt", require_approval AS "requireApproval",
                       revoked_at AS "revokedAt", created_at AS "createdAt"
                FROM workspace_invite_links WHERE workspace_id = ?
                ORDER BY created_at DESC
                """, workspaceId);
    }

    @Transactional
    public void revokeInviteLink(String workspaceId, String actorId, String inviteId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_INVITES);
        int changed = jdbc.update("""
                UPDATE workspace_invite_links SET revoked_at = now()
                WHERE workspace_id = ? AND id = ? AND revoked_at IS NULL
                """, workspaceId, inviteId);
        if (changed == 0) {
            throw new NotFoundException("WORKSPACE_INVITE_NOT_FOUND", "Active workspace invite link was not found.");
        }
        audit(workspaceId, actorId, "INVITE_LINK_REVOKED", inviteId, "Invite link revoked");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRoles(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        List<Map<String, Object>> roles = jdbc.queryForList("""
                SELECT id, name, color, position, is_system AS "systemRole"
                FROM workspace_roles WHERE workspace_id = ?
                ORDER BY position DESC, name
                """, workspaceId);
        for (Map<String, Object> role : roles) {
            role.put("permissions", jdbc.queryForList(
                    "SELECT permission FROM workspace_role_permissions WHERE role_id = ? ORDER BY permission",
                    String.class, role.get("id")));
        }
        return roles;
    }

    @Transactional
    public Map<String, Object> createRole(String workspaceId, String actorId, CreateRoleRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_ROLES);
        Set<WorkspacePermission> permissions = request.permissions() == null
                ? Set.of() : request.permissions();
        authorization.requireCanGrant(workspaceId, actorId, permissions);
        String roleId = createCustomRole(workspaceId, request.name(), request.color(),
                request.position(), permissions, actorId);
        audit(workspaceId, actorId, "ROLE_CREATED", roleId, request.name());
        return role(roleId);
    }

    @Transactional
    public Map<String, Object> updateRole(
            String workspaceId, String actorId, String roleId, UpdateRoleRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_ROLES);
        Map<String, Object> existing = roleForWorkspace(workspaceId, roleId);
        if (Boolean.TRUE.equals(existing.get("systemRole"))) {
            throw new ForbiddenException("SYSTEM_ROLE_PROTECTED", "System roles cannot be modified.");
        }
        Set<WorkspacePermission> permissions = request.permissions() == null
                ? Set.of() : request.permissions();
        authorization.requireCanGrant(workspaceId, actorId, permissions);
        jdbc.update("""
                UPDATE workspace_roles SET name = ?, color = ?, position = ?, updated_at = now()
                WHERE id = ? AND workspace_id = ?
                """, request.name().trim(), request.color(), request.position(), roleId, workspaceId);
        jdbc.update("DELETE FROM workspace_role_permissions WHERE role_id = ?", roleId);
        insertPermissions(roleId, permissions);
        audit(workspaceId, actorId, "ROLE_UPDATED", roleId, request.name());
        return role(roleId);
    }

    @Transactional
    public void deleteRole(String workspaceId, String actorId, String roleId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_ROLES);
        Map<String, Object> role = roleForWorkspace(workspaceId, roleId);
        if (Boolean.TRUE.equals(role.get("systemRole"))) {
            throw new ForbiddenException("SYSTEM_ROLE_PROTECTED", "System roles cannot be deleted.");
        }
        String defaultMemberRoleId = jdbc.queryForObject("""
                SELECT id FROM workspace_roles WHERE workspace_id = ? AND name = 'Member'
                """, String.class, workspaceId);
        jdbc.update("""
                INSERT INTO workspace_member_roles (workspace_id, user_id, role_id)
                SELECT mr.workspace_id, mr.user_id, ?
                FROM workspace_member_roles mr
                WHERE mr.workspace_id = ? AND mr.role_id = ?
                  AND NOT EXISTS (
                      SELECT 1 FROM workspace_member_roles other
                      WHERE other.workspace_id = mr.workspace_id
                        AND other.user_id = mr.user_id AND other.role_id <> ?
                  )
                ON CONFLICT DO NOTHING
                """, defaultMemberRoleId, workspaceId, roleId, roleId);
        jdbc.update("DELETE FROM workspace_roles WHERE id = ? AND workspace_id = ?", roleId, workspaceId);
        audit(workspaceId, actorId, "ROLE_DELETED", roleId, role.get("name").toString());
    }

    @Transactional
    public void assignRole(String workspaceId, String actorId, String targetUserId, String roleId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.ASSIGN_ROLES);
        requireActiveMember(workspaceId, targetUserId);
        Map<String, Object> role = roleForWorkspace(workspaceId, roleId);
        if ("Owner".equals(role.get("name"))) {
            throw new ForbiddenException("OWNER_ROLE_PROTECTED", "The owner role cannot be assigned.");
        }
        Set<WorkspacePermission> permissions = permissions(roleId);
        authorization.requireCanGrant(workspaceId, actorId, permissions);
        assignRoleRow(workspaceId, targetUserId, roleId);
        audit(workspaceId, actorId, "ROLE_ASSIGNED", targetUserId, roleId);
    }

    @Transactional
    public void removeRole(String workspaceId, String actorId, String targetUserId, String roleId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.ASSIGN_ROLES);
        Map<String, Object> role = roleForWorkspace(workspaceId, roleId);
        if ("Owner".equals(role.get("name"))) {
            throw new ForbiddenException("OWNER_ROLE_PROTECTED", "The owner role cannot be removed.");
        }
        Integer assignedRoleCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM workspace_member_roles
                WHERE workspace_id = ? AND user_id = ?
                """, Integer.class, workspaceId, targetUserId);
        if (assignedRoleCount != null && assignedRoleCount <= 1) {
            throw new ConflictException("WORKSPACE_MEMBER_REQUIRES_ROLE",
                    "A member must retain at least one workspace role.");
        }
        jdbc.update("""
                DELETE FROM workspace_member_roles
                WHERE workspace_id = ? AND user_id = ? AND role_id = ?
                """, workspaceId, targetUserId, roleId);
        audit(workspaceId, actorId, "ROLE_REMOVED", targetUserId, roleId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAuditEvents(String workspaceId, String actorId, int limit) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_AUDIT_LOG);
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return jdbc.queryForList("""
                SELECT id, actor_id AS "actorId", action, target_id AS "targetId",
                       details, created_at AS "createdAt"
                FROM workspace_audit_events
                WHERE workspace_id = ? ORDER BY created_at DESC LIMIT ?
                """, workspaceId, safeLimit);
    }

    private Map<String, Object> workspaceRow(String workspaceId) {
        try {
            return jdbc.queryForMap("""
                    SELECT id, name, description, avatar_url AS "avatarUrl",
                           cover_url AS "coverUrl", rules, contact_info AS "contactInfo",
                           chat_wallpaper_url AS "chatWallpaperUrl", owner_id AS "ownerId",
                           conversation_id AS "conversationId",
                           require_member_approval AS "requireMemberApproval",
                           created_at AS "createdAt", updated_at AS "updatedAt"
                    FROM workspaces WHERE id = ?
                    """, workspaceId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_NOT_FOUND", "Workspace was not found.");
        }
    }

    private Map<String, Object> membership(String workspaceId, String userId) {
        try {
            return jdbc.queryForMap("""
                    SELECT workspace_id AS "workspaceId", user_id AS "userId", status,
                           joined_at AS "joinedAt", invited_by_id AS "invitedById"
                    FROM workspace_members WHERE workspace_id = ? AND user_id = ?
                    """, workspaceId, userId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_MEMBER_NOT_FOUND", "Workspace membership was not found.");
        }
    }

    private void upsertMembership(String workspaceId, String userId, String invitedById, String status) {
        jdbc.update("""
                INSERT INTO workspace_members
                    (id, workspace_id, user_id, status, invited_by_id, joined_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, CASE WHEN ? = 'ACTIVE' THEN now() ELSE NULL END, now(), now())
                ON CONFLICT (workspace_id, user_id)
                DO UPDATE SET status = EXCLUDED.status, invited_by_id = EXCLUDED.invited_by_id,
                              joined_at = EXCLUDED.joined_at, approved_by_id = NULL, updated_at = now()
                """, newId(), workspaceId, userId, status, invitedById, status);
    }

    private void assignDefaultMemberRole(String workspaceId, String userId) {
        String roleId = jdbc.queryForObject("""
                SELECT id FROM workspace_roles
                WHERE workspace_id = ? AND name = 'Member'
                """, String.class, workspaceId);
        assignRoleRow(workspaceId, userId, roleId);
    }

    private void assignRoleRow(String workspaceId, String userId, String roleId) {
        jdbc.update("""
                INSERT INTO workspace_member_roles (workspace_id, user_id, role_id)
                VALUES (?, ?, ?) ON CONFLICT DO NOTHING
                """, workspaceId, userId, roleId);
    }

    private String createSystemRole(String workspaceId, String name, String color,
            int position, Set<WorkspacePermission> permissions, String creatorId) {
        return insertRole(workspaceId, name, color, position, true, permissions, creatorId);
    }

    private String createCustomRole(String workspaceId, String name, String color,
            int position, Set<WorkspacePermission> permissions, String creatorId) {
        return insertRole(workspaceId, name, color, position, false, permissions, creatorId);
    }

    private String insertRole(String workspaceId, String name, String color, int position,
            boolean system, Set<WorkspacePermission> permissions, String creatorId) {
        String roleId = newId();
        jdbc.update("""
                INSERT INTO workspace_roles
                    (id, workspace_id, name, color, position, is_system, created_by_id, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, now(), now())
                """, roleId, workspaceId, name, color, position, system, creatorId);
        insertPermissions(roleId, permissions);
        return roleId;
    }

    private void insertPermissions(String roleId, Set<WorkspacePermission> permissions) {
        for (WorkspacePermission permission : permissions) {
            jdbc.update("""
                    INSERT INTO workspace_role_permissions (role_id, permission)
                    VALUES (?, ?)
                    """, roleId, permission.name());
        }
    }

    private Set<WorkspacePermission> permissions(String roleId) {
        List<String> values = jdbc.queryForList(
                "SELECT permission FROM workspace_role_permissions WHERE role_id = ?",
                String.class, roleId);
        EnumSet<WorkspacePermission> result = EnumSet.noneOf(WorkspacePermission.class);
        values.forEach(value -> result.add(WorkspacePermission.valueOf(value)));
        return result;
    }

    private Map<String, Object> roleForWorkspace(String workspaceId, String roleId) {
        try {
            return jdbc.queryForMap("""
                    SELECT id, name, color, position, is_system AS "systemRole"
                    FROM workspace_roles WHERE workspace_id = ? AND id = ?
                    """, workspaceId, roleId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_ROLE_NOT_FOUND", "Workspace role was not found.");
        }
    }

    private Map<String, Object> role(String roleId) {
        Map<String, Object> result = jdbc.queryForMap("""
                SELECT id, workspace_id AS "workspaceId", name, color, position,
                       is_system AS "systemRole"
                FROM workspace_roles WHERE id = ?
                """, roleId);
        result.put("permissions", jdbc.queryForList(
                "SELECT permission FROM workspace_role_permissions WHERE role_id = ? ORDER BY permission",
                String.class, roleId));
        return result;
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

    private void ensureNotBanned(String workspaceId, String userId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM workspace_bans
                WHERE workspace_id = ? AND user_id = ? AND revoked_at IS NULL
                  AND (expires_at IS NULL OR expires_at > now())
                """, Integer.class, workspaceId, userId);
        if (count != null && count > 0) {
            throw new ForbiddenException("WORKSPACE_MEMBER_BANNED", "This account is banned from the workspace.");
        }
    }

    private void audit(String workspaceId, String actorId, String action, String targetId, String details) {
        jdbc.update("""
                INSERT INTO workspace_audit_events
                    (id, workspace_id, actor_id, action, target_id, details, created_at)
                VALUES (?, ?, ?, ?, ?, ?, now())
                """, newId(), workspaceId, actorId, action, targetId, details);
    }

    private Set<WorkspacePermission> withoutOwnerOnlyPermissions() {
        EnumSet<WorkspacePermission> permissions = EnumSet.allOf(WorkspacePermission.class);
        permissions.remove(WorkspacePermission.DELETE_WORKSPACE);
        permissions.remove(WorkspacePermission.TRANSFER_OWNERSHIP);
        return permissions;
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
