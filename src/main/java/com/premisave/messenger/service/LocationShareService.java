package com.premisave.messenger.service;

import com.premisave.messenger.dto.request.LocationUpdateRequest;
import com.premisave.messenger.dto.response.LocationInfo;
import com.premisave.messenger.dto.response.LocationUpdate;
import com.premisave.messenger.dto.websocket.ChatMessage;
import com.premisave.messenger.entity.Chat;
import com.premisave.messenger.entity.Message;
import com.premisave.messenger.enums.MessageType;
import com.premisave.messenger.exception.HttpStatusException;
import com.premisave.messenger.exception.MessageNotFoundException;
import com.premisave.messenger.realtime.RedisMessagePublisher;
import com.premisave.messenger.repository.ChatRepository;
import com.premisave.messenger.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * Location messages: a pin that stays where it was sent, and a live location that follows the sender until they stop it
 * or the time they chose runs out.
 *
 * A live location moves with single-document updates rather than load and save, so a read receipt landing on the same
 * message at the same moment can neither lose a position nor be lost itself. Each update bumps the message version, which
 * makes a stale save elsewhere fail instead of writing the old point back.
 *
 * Whoever is in the chat hears about every move on /user/queue/locations. Ending is done once, by whichever instance
 * claims the message first, so a chat is never told twice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocationShareService {

    private static final int LABEL_MAX = 120;
    private static final int ADDRESS_MAX = 250;
    private static final int SWEEP_BATCH = 200;

    private final MongoTemplate mongoTemplate;
    private final MessageRepository messageRepository;
    private final ChatRepository chatRepository;
    private final ChatService chatService;
    private final RedisMessagePublisher publisher;

    /** The shortest time a live location can be shared for, in minutes. */
    @Value("${location.live-min-minutes:1}")
    private int liveMinMinutes;

    /** The longest time a live location can be shared for, in minutes. */
    @Value("${location.live-max-minutes:1440}")
    private int liveMaxMinutes;

    /** Updates closer together than this are answered with the current point and otherwise ignored. */
    @Value("${location.live-update-min-seconds:2}")
    private int liveUpdateMinSeconds;

    public int getLiveMinMinutes() {
        return Math.max(1, liveMinMinutes);
    }

    public int getLiveMaxMinutes() {
        return Math.max(getLiveMinMinutes(), liveMaxMinutes);
    }

    // ================================================================== sending

    /** Reads and checks the place in a message that is about to be sent. Throws IllegalArgumentException when it is not usable. */
    public Message.Location build(ChatMessage in, LocalDateTime now) {
        checkPoint(in.getLatitude(), in.getLongitude());

        Message.Location place = new Message.Location();
        place.setLatitude(in.getLatitude());
        place.setLongitude(in.getLongitude());
        place.setAccuracyMeters(cleanAccuracy(in.getAccuracyMeters()));
        place.setLabel(clean(in.getLocationLabel(), LABEL_MAX));
        place.setAddress(clean(in.getLocationAddress(), ADDRESS_MAX));
        place.setStartedAt(now);
        place.setUpdatedAt(now);

        Integer minutes = in.getLiveMinutes();
        if (minutes != null && minutes > 0) {
            if (minutes < getLiveMinMinutes() || minutes > getLiveMaxMinutes()) {
                throw new IllegalArgumentException("A live location can be shared for " + getLiveMinMinutes() + " to "
                        + getLiveMaxMinutes() + " minutes");
            }
            place.setLive(true);
            place.setExpiresAt(now.plusMinutes(minutes));
        }
        return place;
    }

    /** The one line the chat list and reply previews show for a location. */
    public String describe(Message.Location place) {
        if (place.isLive()) return "Live location";
        return place.getLabel() == null || place.getLabel().isBlank() ? "Location" : place.getLabel();
    }

    /**
     * A person shares one live location per chat at a time, so starting a new one ends the one before it. Never fails a send.
     */
    public void endEarlierLive(String chatId, String senderId, String exceptMessageId) {
        try {
            Query query = new Query(Criteria.where("chatId").is(chatId)
                    .and("senderId").is(senderId)
                    .and("_id").ne(exceptMessageId)
                    .and("messageType").is(MessageType.LOCATION)
                    .and("location.live").is(true)
                    .and("location.stoppedAt").is(null));
            for (Message earlier : mongoTemplate.find(query, Message.class)) {
                Message ended = markStopped(earlier.getId(), senderId, LocalDateTime.now());
                if (ended != null) publish(ended, LocalDateTime.now());
            }
        } catch (RuntimeException e) {
            log.warn("Could not end the earlier live location of {} in chat {}: {}", senderId, chatId, e.getMessage());
        }
    }

    // ============================================================ live updates

    /** Moves a live location to where the sender is now. Only the sender can, and only while it is going. */
    public LocationUpdate update(String messageId, String userId, LocationUpdateRequest request) {
        Message message = liveMessage(messageId, userId);
        if (!chatService.canAccessChat(message.getChatId(), userId)) {
            throw HttpStatusException.forbidden("You are not a member of this chat");
        }
        checkPoint(request.getLatitude(), request.getLongitude());

        LocalDateTime now = LocalDateTime.now();
        Query query = new Query(Criteria.where("_id").is(messageId)
                .and("senderId").is(userId)
                .and("isActive").is(true)
                .and("location.live").is(true)
                .and("location.stoppedAt").is(null)
                .and("location.expiresAt").gt(now)
                .and("location.updatedAt").lte(now.minusSeconds(Math.max(0, liveUpdateMinSeconds))));
        Update update = new Update()
                .set("location.latitude", request.getLatitude())
                .set("location.longitude", request.getLongitude())
                .set("location.accuracyMeters", cleanAccuracy(request.getAccuracyMeters()))
                .set("location.updatedAt", now)
                .inc("version", 1);
        Message moved = mongoTemplate.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Message.class);
        if (moved != null) {
            publish(moved, now);
            return LocationUpdate.of(moved, now);
        }

        // Nothing matched: it ended a moment ago, or this update came too soon after the last one.
        Message current = messageRepository.findById(messageId).orElse(null);
        if (current != null && current.isActive() && LocationInfo.isRunning(current.getLocation(), now)) {
            return LocationUpdate.of(current, now);
        }
        throw HttpStatusException.gone("LOCATION_SHARE_ENDED", "This live location has ended");
    }

    /** Stops sharing now. Only the sender can. Stopping one that already ended answers with how it stands. */
    public LocationUpdate stop(String messageId, String userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found: " + messageId));
        if (message.getMessageType() != MessageType.LOCATION || message.getLocation() == null || !message.getLocation().isLive()) {
            throw HttpStatusException.badRequest("This location is not shared live");
        }
        if (!userId.equals(message.getSenderId())) {
            throw HttpStatusException.forbidden("Only the person who is sharing can stop it");
        }

        LocalDateTime now = LocalDateTime.now();
        Message stopped = markStopped(messageId, userId, now);
        if (stopped != null) {
            publish(stopped, now);
            log.info("Live location {} stopped by {}", messageId, userId);
            return LocationUpdate.of(stopped, now);
        }
        Message current = messageRepository.findById(messageId).orElse(message);
        return LocationUpdate.of(current, now);
    }

    /** The live locations this person is still sharing, so the app can carry on sending positions after it was closed. */
    public List<LocationUpdate> activeFor(String userId) {
        LocalDateTime now = LocalDateTime.now();
        Query query = new Query(Criteria.where("senderId").is(userId)
                .and("isActive").is(true)
                .and("location.live").is(true)
                .and("location.stoppedAt").is(null)
                .and("location.expiresAt").gt(now));
        return mongoTemplate.find(query, Message.class).stream().map(m -> LocationUpdate.of(m, now)).toList();
    }

    // ================================================================== expiry

    /**
     * Every 30 seconds: ends the live locations whose time ran out and tells the chat. Each one is claimed with a single
     * conditional update, so with several instances running only one of them announces it.
     */
    @Scheduled(fixedDelay = 30_000, initialDelay = 45_000)
    public void endExpired() {
        try {
            LocalDateTime now = LocalDateTime.now();
            Query due = new Query(Criteria.where("location.live").is(true)
                    .and("location.stoppedAt").is(null)
                    .and("location.expiresAt").lte(now)).limit(SWEEP_BATCH);
            for (Message message : mongoTemplate.find(due, Message.class)) {
                try {
                    Message ended = markStopped(message.getId(), null, message.getLocation().getExpiresAt());
                    if (ended != null) publish(ended, now);
                } catch (RuntimeException e) {
                    log.warn("Could not end live location {}: {}", message.getId(), e.getMessage());
                }
            }
        } catch (RuntimeException e) {
            log.warn("Live location expiry sweep failed: {}", e.getMessage());
        }
    }

    // ================================================================= helpers

    /** The message behind a live update: it must exist, be a live location, belong to this person and not be deleted. */
    private Message liveMessage(String messageId, String userId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException("Message not found: " + messageId));
        if (message.getMessageType() != MessageType.LOCATION || message.getLocation() == null || !message.getLocation().isLive()) {
            throw HttpStatusException.badRequest("This location is not shared live");
        }
        if (!userId.equals(message.getSenderId())) {
            throw HttpStatusException.forbidden("Only the person who is sharing can move it");
        }
        if (message.isDeletedForEveryone() || !message.isActive()) {
            throw HttpStatusException.gone("LOCATION_SHARE_ENDED", "This live location has ended");
        }
        return message;
    }

    /** Sets stoppedAt once. Returns the message as it now stands, or null when it was already stopped (or is not live). */
    private Message markStopped(String messageId, String senderId, LocalDateTime stoppedAt) {
        Criteria match = Criteria.where("_id").is(messageId)
                .and("location.live").is(true)
                .and("location.stoppedAt").is(null);
        if (senderId != null) match = match.and("senderId").is(senderId);
        Update update = new Update().set("location.stoppedAt", stoppedAt).inc("version", 1);
        return mongoTemplate.findAndModify(new Query(match), update, FindAndModifyOptions.options().returnNew(true), Message.class);
    }

    /** Tells everyone in the chat. Best effort: a failed push never fails the update. */
    private void publish(Message message, LocalDateTime now) {
        LocationUpdate payload = LocationUpdate.of(message, now);
        Chat chat = chatRepository.findById(message.getChatId()).orElse(null);
        Collection<String> people = chat == null ? List.of(message.getSenderId()) : chat.getParticipantIds();
        for (String id : people) {
            try {
                publisher.convertAndSendToUser(id, "/queue/locations", payload);
            } catch (Exception e) {
                log.warn("Could not send the location of {} to {}: {}", message.getId(), id, e.getMessage());
            }
        }
    }

    private static void checkPoint(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            throw new IllegalArgumentException("A location needs a latitude and a longitude");
        }
        if (latitude.isNaN() || longitude.isNaN() || latitude.isInfinite() || longitude.isInfinite()
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new IllegalArgumentException("That is not a place on Earth");
        }
        if (latitude == 0 && longitude == 0) {
            throw new IllegalArgumentException("The location could not be read. Try again");
        }
    }

    private static Double cleanAccuracy(Double metres) {
        if (metres == null || metres.isNaN() || metres.isInfinite() || metres < 0) return null;
        return Math.min(metres, 100_000d);
    }

    private static String clean(String text, int max) {
        if (text == null) return null;
        String trimmed = text.replaceAll("\\p{Cntrl}", " ").trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
