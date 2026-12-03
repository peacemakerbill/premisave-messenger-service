package com.premisave.messenger.dto.response;

import com.premisave.messenger.entity.Message;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * The small message sent to everyone in the chat each time a live location moves or ends (/user/queue/locations), and the
 * answer to the update and stop endpoints. The full message is not repeated, only the id that tells the app which bubble to move.
 */
@Data
public class LocationUpdate {

    private String messageId;
    private String chatId;
    private String senderId;
    private LocationInfo location;

    public static LocationUpdate of(Message message, LocalDateTime now) {
        LocationUpdate update = new LocationUpdate();
        update.setMessageId(message.getId());
        update.setChatId(message.getChatId());
        update.setSenderId(message.getSenderId());
        update.setLocation(LocationInfo.of(message.getLocation(), now));
        return update;
    }
}
