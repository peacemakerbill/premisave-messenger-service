package com.premisave.messenger.dto.websocket;

import com.premisave.messenger.dto.response.MessageResponse;
import com.premisave.messenger.enums.MessageType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {

    private String id;
    private String chatId;
    private String senderId;
    private String receiverId;
    private String content;
    private MessageType messageType;
    private String mediaUrl;

    // Id returned by POST /api/attachments. The server fills in the type,
    // name, size and link from the stored upload, so the client only sends this.
    private String attachmentId;

    private LocalDateTime timestamp;
    private String status;

    // Location sharing (messageType LOCATION). liveMinutes empty or 0 sends a pin that stays; more makes it a live location.
    private Double latitude;
    private Double longitude;
    private Double accuracyMeters;
    private String locationLabel;
    private String locationAddress;
    private Integer liveMinutes;

    // Reply Support
    private String replyToMessageId;

    private MessageResponse.ReplyPreview replyPreview;

    // Ids of users tagged with @ (the server keeps only members of the chat)
    private java.util.List<String> mentionedUserIds;
    // True when the text tags everyone with @all (the server only honours it in groups)
    private boolean mentionAll;
}