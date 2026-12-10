package com.app.chatapp.relationship.domain.model;
public class RelationshipStatusUpdate {
    private final String userId, status, requestId, mutedUntil;
    private final boolean isFriend;
    private final Boolean blockedByCurrentUser, blockedByOtherUser, mutedByCurrentUser;
    public RelationshipStatusUpdate(String userId, String status, boolean isFriend) {
        this(userId, status, null, isFriend);
    }
    public RelationshipStatusUpdate(String userId, String status, String requestId, boolean isFriend) {
        this(userId, status, requestId, isFriend, null, null, null, null);
    }
    public RelationshipStatusUpdate(String userId, String status, String requestId, boolean isFriend,
            Boolean blockedByCurrentUser, Boolean blockedByOtherUser,
            Boolean mutedByCurrentUser, String mutedUntil) {
        this.userId=userId; this.status=status; this.requestId=requestId; this.isFriend=isFriend;
        this.blockedByCurrentUser=blockedByCurrentUser; this.blockedByOtherUser=blockedByOtherUser;
        this.mutedByCurrentUser=mutedByCurrentUser; this.mutedUntil=mutedUntil;
    }
    public String getUserId(){return userId;} public String getStatus(){return status;}
    public String getRequestId(){return requestId;} public boolean isFriend(){return isFriend;}
    public Boolean getBlockedByCurrentUser(){return blockedByCurrentUser;}
    public Boolean getBlockedByOtherUser(){return blockedByOtherUser;}
    public Boolean getMutedByCurrentUser(){return mutedByCurrentUser;}
    public String getMutedUntil(){return mutedUntil;}
}
