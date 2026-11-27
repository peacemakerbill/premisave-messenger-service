package com.premisave.messenger.settings;

import com.premisave.messenger.dto.response.UserSummaryResponse;
import com.premisave.messenger.exception.HttpStatusException;
import com.premisave.messenger.security.CurrentUserResolver;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The settings of this service for administrators: what each one is, the value in force, where it comes from, and
 * the calls to change it or put it back to .env. Answers with { success, message, data }.
 */
@RestController
@RequestMapping("/api/admin/settings")
public class AdminSettingsController {

    private final RuntimeSettingsService settings;
    private final CurrentUserResolver currentUserResolver;

    public AdminSettingsController(RuntimeSettingsService settings, CurrentUserResolver currentUserResolver) {
        this.settings = settings;
        this.currentUserResolver = currentUserResolver;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@RequestHeader("Authorization") String authHeader) {
        requireAdmin(authHeader);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", settings.info());
        data.put("settings", settings.view());
        return reply(HttpStatus.OK, true, "Settings retrieved", data);
    }

    @PutMapping("/{key:.+}")
    public ResponseEntity<Map<String, Object>> update(@PathVariable String key, @RequestBody Map<String, Object> body,
                                                      @RequestHeader("Authorization") String authHeader) {
        UserSummaryResponse me = requireAdmin(authHeader);
        try {
            Object value = body == null ? null : body.get("value");
            return reply(HttpStatus.OK, true, "Setting saved", settings.update(key, value == null ? null : String.valueOf(value), me.getId()));
        } catch (IllegalArgumentException e) {
            return reply(HttpStatus.BAD_REQUEST, false, e.getMessage(), null);
        }
    }

    @DeleteMapping("/{key:.+}")
    public ResponseEntity<Map<String, Object>> reset(@PathVariable String key, @RequestHeader("Authorization") String authHeader) {
        UserSummaryResponse me = requireAdmin(authHeader);
        try {
            return reply(HttpStatus.OK, true, "Setting reset to the .env value", settings.reset(key, me.getId()));
        } catch (IllegalArgumentException e) {
            return reply(HttpStatus.BAD_REQUEST, false, e.getMessage(), null);
        }
    }

    private UserSummaryResponse requireAdmin(String authHeader) {
        UserSummaryResponse me = currentUserResolver.resolve(authHeader);
        if (!"ADMIN".equalsIgnoreCase(me.getRole())) {
            throw HttpStatusException.forbidden("Only an administrator can see or change settings");
        }
        return me;
    }

    private static ResponseEntity<Map<String, Object>> reply(HttpStatus status, boolean success, String message, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", success);
        body.put("message", message);
        body.put("data", data);
        return ResponseEntity.status(status).body(body);
    }
}
