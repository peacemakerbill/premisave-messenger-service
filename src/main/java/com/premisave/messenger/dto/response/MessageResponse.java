package com.premisave.messenger.dto.response;

import com.premisave.messenger.enums.MessageStatus;
import com.premisave.messenger.enums.MessageType;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class MessageResponse {

    private String id;
    private String chatId;
    private String senderId;
    private String senderName;
    private String senderProfilePic;

    private MessageType messageType;
    private String content;
    private String mediaUrl;
    private String fileName;
    private Long fileSize;
    private String mimeType;
    private String attachmentId;

    // For a call line (messageType CALL): which call, and how it went.
    private String callId;
    private CallSummary call;

    // For a location message (messageType LOCATION): the place, and for a live one whether it is still going.
    private LocationInfo location;

    private MessageStatus status;
    private List<String> readBy;

    private LocalDateTime createdAt;
    private LocalDateTime editedAt;

    // Until when the sender can still edit this message (null once it cannot be edited).
    private LocalDateTime editableUntil;

    private boolean isDeleted;
    private boolean isDeletedForEveryone;

    // Users tagged with @ in the text
    private List<String> mentionedUserIds;
    // True when the text tags everyone with @all
    private boolean mentionAll;

    // Emoji reactions: emoji -> ids of the users who reacted with it
    private Map<String, List<String>> reactions;

    // Reply support
    private String replyToMessageId;

    private ReplyPreview replyPreview;

    @Data
    public static class ReplyPreview {
        private String messageId;
        private String senderId;
        private String senderName;
        private String content;           // Truncated preview
        private MessageType messageType;
        private String mediaUrl;          // For image/video reply preview
    }
}