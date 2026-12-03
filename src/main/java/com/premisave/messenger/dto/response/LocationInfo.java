package com.premisave.messenger.dto.response;

import com.premisave.messenger.entity.Message;
import lombok.Data;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * A shared place as the apps see it. [active] is worked out when it is read, so a live location whose time ran out
 * reads as ended even before the background sweep has marked it.
 */
@Data
public class LocationInfo {

    private double latitude;
    private double longitude;
    private Double accuracyMeters;
    private String label;
    private String address;

    // True for a live location, whether or not it is still going.
    private boolean live;
    // True while a live location is still being shared. Always false for a pin.
    private boolean active;

    private LocalDateTime startedAt;
    private LocalDateTime expiresAt;
    private LocalDateTime updatedAt;
    // When a live location ended, by the sender or by its time running out.
    private LocalDateTime endedAt;

    // The same moments as seconds on the server's own clock, so an app in another time zone, or with a clock that is a
    // little off, still counts down and says "updated 12 seconds ago" correctly. Empty when there is nothing to count.
    private Long secondsLeft;
    private Long updatedSecondsAgo;

    public static LocationInfo of(Message.Location location, LocalDateTime now) {
        if (location == null) return null;
        LocationInfo info = new LocationInfo();
        info.setLatitude(location.getLatitude());
        info.setLongitude(location.getLongitude());
        info.setAccuracyMeters(location.getAccuracyMeters());
        info.setLabel(location.getLabel());
        info.setAddress(location.getAddress());
        info.setLive(location.isLive());
        boolean running = isRunning(location, now);
        info.setActive(running);
        info.setStartedAt(location.getStartedAt());
        info.setExpiresAt(location.getExpiresAt());
        info.setUpdatedAt(location.getUpdatedAt());
        if (location.getUpdatedAt() != null) {
            info.setUpdatedSecondsAgo(Math.max(0, Duration.between(location.getUpdatedAt(), now).getSeconds()));
        }
        if (running) {
            info.setSecondsLeft(Math.max(0, Duration.between(now, location.getExpiresAt()).getSeconds()));
        }
        if (location.isLive()) {
            if (location.getStoppedAt() != null) {
                info.setEndedAt(location.getStoppedAt());
            } else if (location.getExpiresAt() != null && !location.getExpiresAt().isAfter(now)) {
                info.setEndedAt(location.getExpiresAt());
            }
        }
        return info;
    }

    /** A live location that was not stopped and whose time has not run out. */
    public static boolean isRunning(Message.Location location, LocalDateTime now) {
        return location != null && location.isLive() && location.getStoppedAt() == null
                && location.getExpiresAt() != null && location.getExpiresAt().isAfter(now);
    }
}
