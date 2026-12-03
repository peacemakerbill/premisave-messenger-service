package com.premisave.messenger.entity;

import com.premisave.messenger.enums.MessageDeliveryState;
import com.premisave.messenger.enums.MessageStatus;
import com.premisave.messenger.enums.MessageType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "messages")
@CompoundIndexes({
    @CompoundIndex(name = "chat_sender_idx", def = "{'chatId': 1, 'senderId': 1}"),
    @CompoundIndex(name = "chat_timestamp_idx", def = "{'chatId': 1, 'createdAt': -1}"),
    @CompoundIndex(name = "live_location_idx", def = "{'location.live': 1, 'location.stoppedAt': 1, 'location.expiresAt': 1}", sparse = true)
})
public class Message {

    @Id
    private String id;

    private String chatId;
    private String senderId;
    private String receiverId;

    private MessageType messageType = MessageType.TEXT;
    private String content;
    private String mediaUrl;
    private String fileName;
    private Long fileSize;

    // Set when the message carries an uploaded file (see Attachment).
    // The download link is built from this id on every read, so the
    // stored message never holds an expiring URL.
    private String attachmentId;
    private String mimeType;

    private MessageStatus status = MessageStatus.SENT;

    private List<String> readBy = new ArrayList<>();

    @CreatedDate
    private LocalDateTime createdAt;
    
    @LastModifiedDate
    private LocalDateTime updatedAt;
    
    private LocalDateTime editedAt;

    private boolean isDeleted = false;
    private boolean isDeletedForEveryone = false;
    private boolean isActive = true;

    // === IDEMPOTENCY & DELIVERY TRACKING ===
    
    @Indexed(unique = true, sparse = true)
    private String idempotencyKey;
    
    @Version
    private Long version;

    private MessageDeliveryState deliveryState = MessageDeliveryState.PENDING;
    private List<DeliveryReceipt> receipts = new ArrayList<>();
    private LocalDateTime deliveredAt;
    private LocalDateTime failedAt;
    private String failureReason;
    private int retryCount = 0;

    // Set on the call line a call leaves in the chat (messageType CALL). The call itself lives in Call.
    private String callId;

    // Set on a location message (messageType LOCATION): a pin that stays, or a live location that follows the sender until it ends.
    private Location location;

    // Reply support
    private String replyToMessageId;

    // Users tagged with @ in the text. Always members of the chat, never the sender.
    private List<String> mentionedUserIds = new ArrayList<>();
    // True when the text tags everyone with @all. Only groups can do this.
    private boolean mentionAll = false;

    // Emoji reactions: emoji -> ids of the users who reacted with it. Each user has at most one reaction.
    private Map<String, List<String>> reactions = new LinkedHashMap<>();

    // Delete for Me support (per-user deletion)
    private List<String> deletedForUsers = new ArrayList<>();

    // ========================================

    /**
     * A place shared in a chat. A pin keeps the point it was sent with. A live location (live is true) is moved by the
     * sender's phone until it is stopped or expiresAt passes. It counts as ended once stoppedAt is set or expiresAt is behind us.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Location {
        private double latitude;
        private double longitude;
        // Metres of doubt around the point, when the phone said how good the fix was.
        private Double accuracyMeters;
        // A name for the place ("Java House, Westlands") and its address line, when the sender chose a place.
        private String label;
        private String address;
        private boolean live;
        private LocalDateTime startedAt;
        // When a live location ends by itself.
        private LocalDateTime expiresAt;
        // When the point last moved.
        private LocalDateTime updatedAt;
        // When it was stopped by the sender or by the expiry sweep. Empty while it is still going.
        private LocalDateTime stoppedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeliveryReceipt {
        private String recipientId;
        private MessageDeliveryState state;
        private LocalDateTime deliveredAt;
        private String failureReason;
    }
}