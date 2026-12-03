package com.premisave.messenger.dto.request;

import lombok.Data;

/** Where the sender of a live location is now. */
@Data
public class LocationUpdateRequest {

    private Double latitude;
    private Double longitude;
    // Metres of doubt around the point, when the phone knows it.
    private Double accuracyMeters;
}
