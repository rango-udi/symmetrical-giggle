package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.BadRequestException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.ec.chat_backend.communication.conversation.application.service.WorkspaceConversationService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists workspace-owned image assets and custom sticker metadata. */
@Service
public class WorkspaceMediaApplicationService {
    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;
    private final WorkspaceConversationService conversationService;

    public WorkspaceMediaApplicationService(JdbcTemplate jdbc, WorkspaceAuthorizationService authorization,
            WorkspaceConversationService conversationService) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.conversationService = conversationService;
    }

    @Transactional
    public Map<String, Object> registerAsset(String workspaceId, String actorId, String kind,
            String name, String storageKey, String mediaType, long fileSize) {
        String normalizedKind = kind == null ? "" : kind.trim().toUpperCase();
        if (!List.of("AVATAR", "COVER", "CHAT_WALLPAPER", "STICKER").contains(normalizedKind)) {
            throw new BadRequestException("UNSUPPORTED_WORKSPACE_MEDIA_KIND", "Unsupported workspace media kind.");
        }
        authorization.requirePermission(workspaceId, actorId,
                "STICKER".equals(normalizedKind)
                        ? WorkspacePermission.MANAGE_STICKERS
                        : WorkspacePermission.MANAGE_WORKSPACE);
        if ("STICKER".equals(normalizedKind) && (name == null || name.isBlank())) {
            throw new BadRequestException("STICKER_NAME_REQUIRED", "A sticker name is required.");
        }
        String assetId = newId();
        jdbc.update("""
                INSERT INTO workspace_media_assets
                    (id, workspace_id, media_kind, display_name, storage_key,
                     media_type, file_size, uploaded_by_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, now())
                """, assetId, workspaceId, normalizedKind, name, storageKey, mediaType, fileSize, actorId);
        String url = "/api/v1/workspaces/" + workspaceId + "/media/" + assetId;
        if ("AVATAR".equals(normalizedKind)) {
            jdbc.update("UPDATE workspaces SET avatar_url = ?, updated_at = now() WHERE id = ?", url, workspaceId);
        } else if ("COVER".equals(normalizedKind)) {
            jdbc.update("UPDATE workspaces SET cover_url = ?, updated_at = now() WHERE id = ?", url, workspaceId);
        } else if ("CHAT_WALLPAPER".equals(normalizedKind)) {
            jdbc.update("UPDATE workspaces SET chat_wallpaper_url = ?, updated_at = now() WHERE id = ?", url, workspaceId);
        } else {
            jdbc.update("""
                    INSERT INTO workspace_stickers (id, workspace_id, name, asset_id, created_by_id, created_at)
                    VALUES (?, ?, ?, ?, ?, now())
                    """, newId(), workspaceId, name.trim(), assetId, actorId);
        }
        Map<String, Object> workspace = jdbc.queryForMap("""
                SELECT conversation_id AS "conversationId", name, description,
                       avatar_url AS "avatarUrl", chat_wallpaper_url AS "chatWallpaperUrl"
                FROM workspaces WHERE id = ?
                """, workspaceId);
        conversationService.updateWorkspaceMetadata(
                (String) workspace.get("conversationId"),
                (String) workspace.get("name"),
                (String) workspace.get("description"),
                (String) workspace.get("avatarUrl"),
                (String) workspace.get("chatWallpaperUrl"));
        return asset(assetId, workspaceId, actorId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listStickers(String workspaceId, String actorId) {
        authorization.requireMember(workspaceId, actorId);
        return jdbc.queryForList("""
                SELECT s.id, s.name, s.asset_id AS "assetId",
                       '/api/v1/workspaces/' || s.workspace_id || '/media/' || s.asset_id AS "assetUrl",
                       s.created_by_id AS "createdById", s.created_at AS "createdAt"
                FROM workspace_stickers s
                WHERE s.workspace_id = ? AND s.archived_at IS NULL
                ORDER BY s.name
                """, workspaceId);
    }

    @Transactional
    public String deleteSticker(String workspaceId, String actorId, String stickerId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.MANAGE_STICKERS);
        Map<String, Object> sticker;
        try {
            sticker = jdbc.queryForMap("""
                    SELECT s.asset_id AS "assetId", a.storage_key AS "storageKey"
                    FROM workspace_stickers s
                    JOIN workspace_media_assets a ON a.id = s.asset_id
                    WHERE s.workspace_id = ? AND s.id = ? AND s.archived_at IS NULL
                    """, workspaceId, stickerId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_STICKER_NOT_FOUND", "Workspace sticker was not found.");
        }
        jdbc.update("DELETE FROM workspace_stickers WHERE workspace_id = ? AND id = ?", workspaceId, stickerId);
        jdbc.update("DELETE FROM workspace_media_assets WHERE id = ? AND workspace_id = ?",
                sticker.get("assetId"), workspaceId);
        return (String) sticker.get("storageKey");
    }

    @Transactional(readOnly = true)
    public Map<String, Object> asset(String assetId, String workspaceId, String actorId) {
        authorization.requireMember(workspaceId, actorId);
        try {
            return jdbc.queryForMap("""
                    SELECT id, workspace_id AS "workspaceId", media_kind AS "mediaKind",
                           storage_key AS "storageKey", media_type AS "mediaType",
                           file_size AS "fileSize", display_name AS "displayName"
                    FROM workspace_media_assets WHERE id = ? AND workspace_id = ?
                    """, assetId, workspaceId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_MEDIA_NOT_FOUND", "Workspace media asset was not found.");
        }
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
