package com.ec.chat_backend.social.friend.presentation;

import java.time.Instant;

public class RelationshipStatusResponse {
    private boolean isFriend;
    private String requestStatus;
    private String requestId;
    private boolean blockedByCurrentUser;
    private boolean blockedByOtherUser;
    private boolean mutedByCurrentUser;
    private Instant mutedUntil;

    public RelationshipStatusResponse() {}
    public RelationshipStatusResponse(boolean isFriend, String requestStatus, String requestId) {
        this(isFriend, requestStatus, requestId, false, false, false, null);
    }
    public RelationshipStatusResponse(boolean isFriend, String requestStatus, String requestId,
            boolean blockedByCurrentUser, boolean blockedByOtherUser,
            boolean mutedByCurrentUser, Instant mutedUntil) {
        this.isFriend = isFriend;
        this.requestStatus = requestStatus;
        this.requestId = requestId;
        this.blockedByCurrentUser = blockedByCurrentUser;
        this.blockedByOtherUser = blockedByOtherUser;
        this.mutedByCurrentUser = mutedByCurrentUser;
        this.mutedUntil = mutedUntil;
    }
    public boolean isIsFriend() { return isFriend; }
    public void setIsFriend(boolean friend) { isFriend = friend; }
    public String getRequestStatus() { return requestStatus; }
    public void setRequestStatus(String value) { requestStatus = value; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String value) { requestId = value; }
    public boolean isBlockedByCurrentUser() { return blockedByCurrentUser; }
    public void setBlockedByCurrentUser(boolean value) { blockedByCurrentUser = value; }
    public boolean isBlockedByOtherUser() { return blockedByOtherUser; }
    public void setBlockedByOtherUser(boolean value) { blockedByOtherUser = value; }
    public boolean isMutedByCurrentUser() { return mutedByCurrentUser; }
    public void setMutedByCurrentUser(boolean value) { mutedByCurrentUser = value; }
    public Instant getMutedUntil() { return mutedUntil; }
    public void setMutedUntil(Instant value) { mutedUntil = value; }
}
