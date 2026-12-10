package com.app.chatapp.relationship.infrastructure.network.dto;
import com.google.gson.annotations.SerializedName;
public class BlockUserRequestDto {
    @SerializedName("blockedId") public final String blockedId;
    @SerializedName("reason") public final String reason;
    public BlockUserRequestDto(String blockedId, String reason) {
        this.blockedId = blockedId; this.reason = reason;
    }
}
