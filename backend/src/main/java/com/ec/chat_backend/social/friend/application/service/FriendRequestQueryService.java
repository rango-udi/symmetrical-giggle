package com.ec.chat_backend.social.friend.application.service;

import com.ec.chat_backend.social.friend.domain.model.FriendRequestPage;
import com.ec.chat_backend.social.friend.domain.model.MuteRelationship;
import com.ec.chat_backend.social.friend.domain.repository.BlockRelationshipRepository;
import com.ec.chat_backend.social.friend.domain.repository.FriendRequestRepository;
import com.ec.chat_backend.social.friend.domain.repository.FriendshipRepository;
import com.ec.chat_backend.social.friend.domain.repository.MuteRelationshipRepository;
import com.ec.chat_backend.social.friend.presentation.RelationshipStatusResponse;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Handles read-only queries for relationship state and pending requests. */
@Service
public class FriendRequestQueryService {
    private final FriendRequestRepository repository;
    private final FriendshipRepository friendshipRepository;
    private final BlockRelationshipRepository blockRepository;
    private final MuteRelationshipRepository muteRepository;

    public FriendRequestQueryService(FriendRequestRepository repository,
            FriendshipRepository friendshipRepository,
            BlockRelationshipRepository blockRepository,
            MuteRelationshipRepository muteRepository) {
        this.repository = repository;
        this.friendshipRepository = friendshipRepository;
        this.blockRepository = blockRepository;
        this.muteRepository = muteRepository;
    }

    @Transactional(readOnly = true)
    public RelationshipStatusResponse getRelationshipStatus(String userId, String otherUserId) {
        boolean friend = friendshipRepository.existsByUserPair(userId, otherUserId);
        var pending = repository.findPendingBetween(userId, otherUserId);
        String status = pending.map(r -> r.getStatus().name()).orElse(null);
        String id = pending.map(com.ec.chat_backend.social.friend.domain.model.FriendRequest::getId).orElse(null);
        boolean blockedByCurrent = blockRepository.findByBlockerAndBlocked(userId, otherUserId).isPresent();
        boolean blockedByOther = blockRepository.findByBlockerAndBlocked(otherUserId, userId).isPresent();
        Instant now = Instant.now();
        var activeMute = muteRepository.findByMuterAndMuted(userId, otherUserId)
                .filter(m -> m.getMutedUntil() == null || m.getMutedUntil().isAfter(now));
        Instant mutedUntil = activeMute.map(MuteRelationship::getMutedUntil).orElse(null);
        return new RelationshipStatusResponse(friend, status, id,
                blockedByCurrent, blockedByOther, activeMute.isPresent(), mutedUntil);
    }

    @Transactional(readOnly = true)
    public FriendRequestPage listOutgoing(String senderId, int page, int size) {
        return repository.findBySenderId(senderId, page, size);
    }
    @Transactional(readOnly = true)
    public FriendRequestPage listIncoming(String receiverId, int page, int size) {
        return repository.findByReceiverId(receiverId, page, size);
    }
}
