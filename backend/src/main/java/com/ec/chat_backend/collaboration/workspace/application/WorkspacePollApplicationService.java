package com.ec.chat_backend.collaboration.workspace.application;

import com.ec.chat_backend.api.error.BadRequestException;
import com.ec.chat_backend.api.error.ConflictException;
import com.ec.chat_backend.api.error.ForbiddenException;
import com.ec.chat_backend.api.error.NotFoundException;
import com.ec.chat_backend.collaboration.workspace.domain.model.WorkspacePermission;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.CreatePollRequest;
import com.ec.chat_backend.collaboration.workspace.presentation.WorkspaceRequests.VoteRequest;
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

/** Manages workspace polls, options, votes, and poll lifecycle. */
@Service
public class WorkspacePollApplicationService {
    private final JdbcTemplate jdbc;
    private final WorkspaceAuthorizationService authorization;

    public WorkspacePollApplicationService(JdbcTemplate jdbc, WorkspaceAuthorizationService authorization) {
        this.jdbc = jdbc;
        this.authorization = authorization;
    }

    @Transactional
    public Map<String, Object> createPoll(String workspaceId, String actorId, CreatePollRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.CREATE_POLLS);
        if (request.options().size() < 2 || request.options().stream().map(String::trim).distinct().count() < 2) {
            throw new BadRequestException("INVALID_POLL_OPTIONS", "A poll requires at least two distinct options.");
        }
        if (request.closesAt() != null && !request.closesAt().isAfter(Instant.now())) {
            throw new BadRequestException("INVALID_POLL_CLOSING_TIME", "Poll closing time must be in the future.");
        }
        String pollId = newId();
        jdbc.update("""
                INSERT INTO workspace_polls
                    (id, workspace_id, question, multiple_choice, anonymous, closes_at,
                     created_by_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, now())
                """, pollId, workspaceId, request.question().trim(), request.multipleChoice(),
                request.anonymous(), timestamp(request.closesAt()), actorId);
        int position = 0;
        for (String option : request.options()) {
            jdbc.update("""
                    INSERT INTO workspace_poll_options (id, poll_id, option_text, position)
                    VALUES (?, ?, ?, ?)
                    """, newId(), pollId, option.trim(), position++);
        }
        audit(workspaceId, actorId, "POLL_CREATED", pollId, request.question());
        return pollDetail(workspaceId, actorId, pollId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPolls(String workspaceId, String actorId) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VIEW_WORKSPACE);
        List<Map<String, Object>> polls = jdbc.queryForList("""
                SELECT id, question, multiple_choice AS "multipleChoice",
                       anonymous, closes_at AS "closesAt", created_by_id AS "createdById",
                       created_at AS "createdAt"
                FROM workspace_polls WHERE workspace_id = ?
                ORDER BY created_at DESC
                """, workspaceId);
        for (Map<String, Object> poll : polls) {
            poll.put("options", options((String) poll.get("id"), Boolean.TRUE.equals(poll.get("anonymous")), actorId));
            poll.put("totalVotes", totalVotes((String) poll.get("id")));
            poll.put("closed", isPollClosed((String) poll.get("id")));
        }
        return polls;
    }

    @Transactional
    public Map<String, Object> vote(
            String workspaceId, String actorId, String pollId, VoteRequest request) {
        authorization.requirePermission(workspaceId, actorId, WorkspacePermission.VOTE_POLLS);
        Map<String, Object> poll = requirePoll(workspaceId, pollId);
        if (isPollClosed(pollId)) {
            throw new ConflictException("POLL_CLOSED", "This poll is closed.");
        }
        boolean multipleChoice = Boolean.TRUE.equals(poll.get("multipleChoice"));
        if (!multipleChoice && request.optionIds().size() != 1) {
            throw new BadRequestException("SINGLE_CHOICE_POLL", "Select exactly one option for this poll.");
        }
        Set<String> optionIds = new LinkedHashSet<>(request.optionIds());
        if (optionIds.isEmpty()) {
            throw new BadRequestException("POLL_OPTION_REQUIRED", "At least one poll option is required.");
        }
        for (String optionId : optionIds) {
            Integer exists = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM workspace_poll_options
                    WHERE poll_id = ? AND id = ?
                    """, Integer.class, pollId, optionId);
            if (exists == null || exists == 0) {
                throw new NotFoundException("POLL_OPTION_NOT_FOUND", "Poll option was not found.");
            }
        }
        if (!multipleChoice) {
            jdbc.update("DELETE FROM workspace_poll_votes WHERE poll_id = ? AND voter_id = ?",
                    pollId, actorId);
        }
        for (String optionId : optionIds) {
            jdbc.update("""
                    INSERT INTO workspace_poll_votes (id, poll_id, option_id, voter_id, created_at)
                    VALUES (?, ?, ?, ?, now())
                    ON CONFLICT (poll_id, option_id, voter_id) DO NOTHING
                    """, newId(), pollId, optionId, actorId);
        }
        return pollDetail(workspaceId, actorId, pollId);
    }

    @Transactional
    public Map<String, Object> closePoll(String workspaceId, String actorId, String pollId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> poll = requirePoll(workspaceId, pollId);
        if (!authorization.hasPermission(workspaceId, actorId, WorkspacePermission.MANAGE_POLLS)
                && !actorId.equals(poll.get("createdById"))) {
            throw new ForbiddenException("POLL_MANAGEMENT_DENIED",
                    "Only the poll creator or a poll manager can close this poll.");
        }
        jdbc.update("""
                UPDATE workspace_polls SET closed_at = COALESCE(closed_at, now())
                WHERE id = ? AND workspace_id = ?
                """, pollId, workspaceId);
        audit(workspaceId, actorId, "POLL_CLOSED", pollId, "Poll closed");
        return pollDetail(workspaceId, actorId, pollId);
    }

    private Map<String, Object> pollDetail(String workspaceId, String actorId, String pollId) {
        authorization.requireMember(workspaceId, actorId);
        Map<String, Object> poll = requirePoll(workspaceId, pollId);
        poll.put("options", options(pollId, Boolean.TRUE.equals(poll.get("anonymous")), actorId));
        poll.put("totalVotes", totalVotes(pollId));
        poll.put("closed", isPollClosed(pollId));
        return poll;
    }

    private Map<String, Object> requirePoll(String workspaceId, String pollId) {
        try {
            return jdbc.queryForMap("""
                    SELECT id, workspace_id AS "workspaceId", question,
                           multiple_choice AS "multipleChoice", anonymous,
                           closes_at AS "closesAt", closed_at AS "closedAt",
                           created_by_id AS "createdById", created_at AS "createdAt"
                    FROM workspace_polls WHERE workspace_id = ? AND id = ?
                    """, workspaceId, pollId);
        } catch (EmptyResultDataAccessException exception) {
            throw new NotFoundException("WORKSPACE_POLL_NOT_FOUND", "Workspace poll was not found.");
        }
    }

    private List<Map<String, Object>> options(String pollId, boolean anonymous, String actorId) {
        List<Map<String, Object>> result = jdbc.queryForList("""
                SELECT o.id, o.option_text AS "text", o.position,
                       COUNT(v.id) AS votes,
                       COUNT(v.id) FILTER (WHERE v.voter_id = ?) > 0 AS "votedByMe"
                FROM workspace_poll_options o
                LEFT JOIN workspace_poll_votes v ON v.option_id = o.id
                WHERE o.poll_id = ?
                GROUP BY o.id, o.option_text, o.position
                ORDER BY o.position
                """, actorId, pollId);
        for (Map<String, Object> option : result) {
            if (!anonymous) {
                option.put("voterIds", jdbc.queryForList(
                        "SELECT voter_id FROM workspace_poll_votes WHERE option_id = ? ORDER BY created_at",
                        String.class, option.get("id")));
            }
        }
        return result;
    }


    private boolean isPollClosed(String pollId) {
        Boolean closed = jdbc.queryForObject("""
                SELECT closed_at IS NOT NULL OR (closes_at IS NOT NULL AND closes_at <= now())
                FROM workspace_polls WHERE id = ?
                """, Boolean.class, pollId);
        return Boolean.TRUE.equals(closed);
    }

    private int totalVotes(String pollId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT voter_id) FROM workspace_poll_votes WHERE poll_id = ?",
                Integer.class, pollId);
        return count == null ? 0 : count;
    }

    private Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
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
