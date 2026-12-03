package com.premisave.messenger.settings;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Everything this service lets an administrator change, and which requests each feature switch stops. */
@Component
public class SettingsCatalog {

    /** A request the feature switch stops while it is off. [method] is * for any method. A path that starts with = must match exactly. */
    public record FeatureRoute(String method, String pathPrefix, String feature, String message) {
        boolean matches(String requestMethod, String path) {
            if (!"*".equals(method) && !method.equalsIgnoreCase(requestMethod)) {
                return false;
            }
            if (pathPrefix.startsWith("=")) {
                return path.equals(pathPrefix.substring(1));
            }
            return path.equals(pathPrefix) || path.startsWith(pathPrefix + "/");
        }
    }

    private final List<SettingDef> settings = List.of(
            SettingDef.url("auth.service.url", "Auth service address", "Addresses", "Where the auth service can be reached.", "AUTH_SERVICE_URL", false),
            SettingDef.url("storage.public-base-url", "Public file address", "Addresses", "The address chat files are served from.", "STORAGE_PUBLIC_BASE_URL", true),
            SettingDef.url("group-invite.link-base-url", "Group invite link address", "Addresses", "The start of every group invite link.", "GROUP_INVITE_BASE_URL", true),
            SettingDef.url("calls.link-base-url", "Call link address", "Calls", "The start of every call link.", "CALLS_LINK_BASE_URL", true),
            SettingDef.url("calls.livekit-url", "LiveKit socket address", "Calls", "The LiveKit server apps connect to.", "LIVEKIT_URL", true),
            SettingDef.url("calls.livekit-api-url", "LiveKit API address", "Calls", "The LiveKit server this service calls.", "LIVEKIT_API_URL", true),
            SettingDef.number("calls.ring-timeout-seconds", "Ring time (seconds)", "Calls", "How long a call rings before it is missed.", "CALLS_RING_TIMEOUT_SECONDS", true),
            SettingDef.number("calls.max-participants", "People in one call", "Calls", "The most people allowed in a call.", "CALLS_MAX_PARTICIPANTS", true),
            SettingDef.number("calls.link-ttl-hours", "Call link life (hours)", "Calls", "How long a call link stays valid.", "CALLS_LINK_TTL_HOURS", true),
            SettingDef.number("calls.chat-max-length", "Call chat message length", "Calls", "Longest message in a call chat.", "CALLS_CHAT_MAX_LENGTH", true),
            SettingDef.number("message.edit-window-hours", "Edit window (hours)", "Messages", "How long after sending a message can be edited.", "MESSAGE_EDIT_WINDOW_HOURS", true),
            SettingDef.number("location.live-min-minutes", "Live location, shortest (minutes)", "Messages", "The shortest time a live location can be shared for.", "LOCATION_LIVE_MIN_MINUTES", true),
            SettingDef.number("location.live-max-minutes", "Live location, longest (minutes)", "Messages", "The longest time a live location can be shared for.", "LOCATION_LIVE_MAX_MINUTES", true),
            SettingDef.number("location.live-update-min-seconds", "Live location update gap (seconds)", "Messages", "Position updates closer together than this are ignored.", "LOCATION_LIVE_UPDATE_MIN_SECONDS", true),
            SettingDef.flag("notifications.email-enabled", "Email notifications", "Messages", "Send emails for mentions and missed messages.", "NOTIFICATION_EMAILS_ENABLED", true),
            SettingDef.number("notifications.mention-email-cooldown-minutes", "Mention email gap (minutes)", "Messages", "The shortest time between two mention emails to one person.", "MENTION_EMAIL_COOLDOWN_MINUTES", true),
            SettingDef.number("status.max-hours", "Status life, longest (hours)", "Status", "The longest a status can stay up.", "STATUS_MAX_HOURS", true),
            SettingDef.number("status.default-hours", "Status life, default (hours)", "Status", "How long a status stays up when nothing is chosen.", "STATUS_DEFAULT_HOURS", true),
            SettingDef.number("status.text-max-length", "Status text length", "Status", "Longest text in a status.", "STATUS_TEXT_MAX_LENGTH", true),
            SettingDef.number("status.comment-max-length", "Status comment length", "Status", "Longest comment on a status.", "STATUS_COMMENT_MAX_LENGTH", true),
            SettingDef.flag("status.past-visible-to-followers", "Followers see past statuses", "Status", "Show expired statuses to followers.", "STATUS_PAST_VISIBLE_TO_FOLLOWERS", true),
            SettingDef.number("group-invite.max-expiry-hours", "Group invite life, longest (hours)", "Groups", "The longest an invite link can last.", "GROUP_INVITE_MAX_EXPIRY_HOURS", true),
            SettingDef.feature("feature.messaging", "Sending messages", "People can send messages."),
            SettingDef.feature("feature.calls", "Calls", "People can start calls."),
            SettingDef.feature("feature.group-creation", "New groups", "People can create groups."),
            SettingDef.feature("feature.status-posting", "Posting a status", "People can post a status."),
            SettingDef.feature("feature.file-uploads", "File uploads", "People can send files and pictures.")
    );

    private final List<FeatureRoute> routes = List.of(
            new FeatureRoute("POST", "=/api/messages", "feature.messaging", "Sending messages is switched off for now. Please try again later."),
            new FeatureRoute("POST", "/api/calls", "feature.calls", "Calls are switched off for now. Please try again later."),
            new FeatureRoute("POST", "/api/groups", "feature.group-creation", "Creating groups is switched off for now. Please try again later."),
            new FeatureRoute("POST", "/api/status", "feature.status-posting", "Posting a status is switched off for now. Please try again later."),
            new FeatureRoute("POST", "/api/attachments", "feature.file-uploads", "File uploads are switched off for now. Please try again later."),
            new FeatureRoute("POST", "/api/media", "feature.file-uploads", "File uploads are switched off for now. Please try again later.")
    );

    public List<SettingDef> all() {
        return settings;
    }

    public Optional<SettingDef> find(String key) {
        return settings.stream().filter(d -> d.key().equals(key)).findFirst();
    }

    public List<FeatureRoute> routes() {
        return routes;
    }
}
