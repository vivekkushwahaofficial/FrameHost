package com.framehost.room.dto;

import java.time.Instant;

import com.framehost.device.DeviceRole;

// Response returned when the original Host rejoins.
public record HostRejoinResponse(
        String roomCode,
        String deviceId,
        String deviceName,
        DeviceRole role,
        Instant joinedAt,
        int deviceCount,
        int maxDevices
        ) {

}
