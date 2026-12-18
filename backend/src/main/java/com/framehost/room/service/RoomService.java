package com.framehost.room.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.framehost.analytics.service.AnalyticsService;
import com.framehost.common.AuthorizationException;
import com.framehost.device.Device;
import com.framehost.device.DeviceRole;
import com.framehost.device.dto.DeviceManagementResponse;
import com.framehost.device.dto.DeviceResponse;
import com.framehost.device.service.DeviceAuthenticationService;
import com.framehost.device.service.DeviceNotFoundException;
import com.framehost.device.service.DeviceTokenService;
import com.framehost.media.model.MediaSession;
import com.framehost.room.dto.ClearMediaSessionResponse;
import com.framehost.room.dto.CreateMediaSessionRequest;
import com.framehost.room.dto.CreateRoomResponse;
import com.framehost.room.dto.EndRoomResponse;
import com.framehost.room.dto.HostRejoinResponse;
import com.framehost.room.dto.JoinRoomRequest;
import com.framehost.room.dto.JoinRoomResponse;
import com.framehost.room.dto.MediaSessionResponse;
import com.framehost.room.model.Room;
import com.framehost.room.repository.InMemoryRoomRepository;

// Contains the business logic for room and device management.
@Service
public class RoomService {

    private static final int MAX_GENERATION_ATTEMPTS = 5;

    private final InMemoryRoomRepository roomRepository;
    private final RoomCodeGenerator roomCodeGenerator;
    private final DeviceTokenService deviceTokenService;
    private final DeviceAuthenticationService authenticationService;
    private final AnalyticsService analyticsService;

    // Constructor injection.
    public RoomService(
            InMemoryRoomRepository roomRepository,
            RoomCodeGenerator roomCodeGenerator,
            DeviceTokenService deviceTokenService,
            DeviceAuthenticationService authenticationService,
            AnalyticsService analyticsService
    ) {
        this.roomRepository = roomRepository;
        this.roomCodeGenerator = roomCodeGenerator;
        this.deviceTokenService = deviceTokenService;
        this.authenticationService = authenticationService;
        this.analyticsService = analyticsService;
    }

    // Creates a room and registers its creator as Host.
    public CreateRoomResponse createRoom() {

        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {

            String roomCode = roomCodeGenerator.generate();

            Room room = new Room(roomCode, Instant.now());

            String hostDeviceId = UUID.randomUUID().toString();
            String deviceToken = deviceTokenService.generateToken();
            String tokenHash = deviceTokenService.hashToken(deviceToken);

            Device host = new Device(
                    hostDeviceId,
                    "Host",
                    DeviceRole.HOST,
                    Instant.now()
            );

            if (!room.addDevice(host, tokenHash)) {
                throw new IllegalStateException(
                        "Unable to register the Host device."
                );
            }

            if (roomRepository.saveIfAbsent(room)) {

                // Record analytics only after successful room creation.
                analyticsService.recordRoomCreatedSafely();

                return new CreateRoomResponse(
                        room.roomCode(),
                        host.deviceId(),
                        deviceToken,
                        host.role(),
                        room.createdAt(),
                        room.deviceCount(),
                        Room.MAX_DEVICES
                );
            }
        }

        throw new IllegalStateException(
                "Unable to generate a unique room code. Please try again."
        );
    }

    // Joins an existing room as a Follower.
    public JoinRoomResponse joinRoom(
            String roomCode,
            JoinRoomRequest request
    ) {

        Room room = findRoom(roomCode);

        if (!room.isActive()) {
            throw new RoomOperationConflictException(
                    "Cannot join an inactive room."
            );
        }

        String deviceId = UUID.randomUUID().toString();
        String deviceToken = deviceTokenService.generateToken();
        String tokenHash = deviceTokenService.hashToken(deviceToken);

        Device device = new Device(
                deviceId,
                request.deviceName().trim(),
                DeviceRole.FOLLOWER,
                Instant.now()
        );

        if (!room.addDevice(device, tokenHash)) {
            throw new RoomFullException(room.roomCode());
        }

        return new JoinRoomResponse(
                room.roomCode(),
                device.deviceId(),
                device.deviceName(),
                deviceToken,
                device.role(),
                device.joinedAt(),
                room.deviceCount(),
                Room.MAX_DEVICES
        );
    }

    // Returns the room's device list to its authenticated Host only.
    public List<DeviceResponse> getDevices(
            String roomCode,
            String authorizationHeader
    ) {
        Room room = findRoom(roomCode);

        synchronized (room) {
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHostOnline(room, authenticatedDevice);

            return room.getDevices()
                    .stream()
                    .map(device -> new DeviceResponse(
                            device.deviceId(),
                            device.deviceName(),
                            device.role(),
                            device.joinedAt(),
                            room.getPlaybackPermissions(device.deviceId())
                    ))
                    .toList();
        }
    }

    // Allows a Host to leave temporarily or a Follower to leave permanently.
    public DeviceManagementResponse leaveRoom(
            String roomCode,
            String authorizationHeader
    ) {

        Room room = findRoom(roomCode);

        synchronized (room) {

            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            // Host departure preserves the room and all its participants.
            if (authenticatedDevice.role() == DeviceRole.HOST) {

                boolean markedOffline = room.markHostOffline(Instant.now());

                if (!markedOffline) {
                    throw new RoomOperationConflictException(
                            "Host is already offline or the room is inactive."
                    );
                }

                return new DeviceManagementResponse(
                        room.roomCode(),
                        authenticatedDevice.deviceId(),
                        "Host left temporarily. Rejoin within five minutes.",
                        room.deviceCount()
                );
            }

            // Followers leave independently.
            Device removedDevice = room.removeOwnDevice(
                    authenticatedDevice.deviceId()
            );

            if (removedDevice == null) {
                throw new DeviceNotFoundException(
                        authenticatedDevice.deviceId()
                );
            }

            return new DeviceManagementResponse(
                    room.roomCode(),
                    removedDevice.deviceId(),
                    "Device left the room successfully.",
                    room.deviceCount()
            );
        }
    }

    // Allows the original Host to rejoin during the grace period.
    public HostRejoinResponse rejoinHost(
            String roomCode,
            String authorizationHeader
    ) {

        Room room = findRoom(roomCode);

        synchronized (room) {

            // Authenticate using the original Host device token.
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHost(authenticatedDevice);

            // Restore Host presence only within the five-minute window.
            if (!room.rejoinHost(Instant.now())) {
                throw new RoomOperationConflictException(
                        "Host rejoin period has expired or the Host is already online."
                );
            }

            return new HostRejoinResponse(
                    room.roomCode(),
                    authenticatedDevice.deviceId(),
                    authenticatedDevice.deviceName(),
                    authenticatedDevice.role(),
                    authenticatedDevice.joinedAt(),
                    room.deviceCount(),
                    Room.MAX_DEVICES
            );
        }
    }

    // Allows the authenticated Host to remove another device.
    public DeviceManagementResponse removeDevice(
            String roomCode,
            String targetDeviceId,
            String authorizationHeader
    ) {
        Room room = findRoom(roomCode);

        synchronized (room) {
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHostOnline(room, authenticatedDevice);

            Device targetDevice = room.findDevice(targetDeviceId);

            if (targetDevice == null) {
                throw new DeviceNotFoundException(targetDeviceId);
            }

            if (targetDevice.role() == DeviceRole.HOST) {
                throw new RoomOperationConflictException(
                        "The Host device cannot be removed."
                );
            }

            Device removedDevice = room.removeDevice(targetDeviceId);

            if (removedDevice == null) {
                throw new DeviceNotFoundException(targetDeviceId);
            }

            return new DeviceManagementResponse(
                    room.roomCode(),
                    removedDevice.deviceId(),
                    "Device removed successfully.",
                    room.deviceCount()
            );
        }
    }

    // Creates or replaces a local media session for the authenticated Host.
    public MediaSessionResponse createMediaSession(
            String roomCode,
            CreateMediaSessionRequest request,
            String authorizationHeader
    ) {
        Room room = findRoom(roomCode);

        synchronized (room) {
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHostOnline(room, authenticatedDevice);

            MediaSession session = room.createMediaSession(
                    authenticatedDevice.deviceId(),
                    request.fileName(),
                    request.mimeType(),
                    request.fileSizeBytes()
            );

            return MediaSessionResponse.from(room.roomCode(), session);
        }
    }

    // Clears the local media session for the authenticated Host.
    public ClearMediaSessionResponse clearMediaSession(
            String roomCode,
            String authorizationHeader
    ) {
        Room room = findRoom(roomCode);

        synchronized (room) {
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHostOnline(room, authenticatedDevice);

            room.clearMediaSession(authenticatedDevice.deviceId());

            return new ClearMediaSessionResponse(
                    room.roomCode(),
                    "Media session cleared successfully."
            );
        }
    }

    // Allows only the authenticated Host to end an active room.
    public EndRoomResponse endRoom(
            String roomCode,
            String authorizationHeader
    ) {
        Room room = findRoom(roomCode);

        synchronized (room) {
            Device authenticatedDevice = authenticationService.authenticate(
                    room,
                    authorizationHeader
            );

            requireHostOnline(room, authenticatedDevice);

            if (!room.isActive()) {
                throw new RoomOperationConflictException(
                        "This room has already ended."
                );
            }

            if (!room.end()) {
                throw new RoomOperationConflictException(
                        "Unable to end the room."
                );
            }

            return new EndRoomResponse(
                    room.roomCode(),
                    room.status(),
                    room.endedAt(),
                    "Room ended successfully."
            );
        }
    }

    // Finds a room using its normalized room code.
    private Room findRoom(String roomCode) {

        String normalizedRoomCode = roomCode.trim().toUpperCase();

        return roomRepository.findByRoomCode(normalizedRoomCode)
                .orElseThrow(
                        () -> new RoomNotFoundException(normalizedRoomCode)
                );
    }

    // Ensures that the authenticated device is the Host.
    private void requireHost(Device device) {

        if (device.role() != DeviceRole.HOST) {
            throw new AuthorizationException(
                    "Only the Host can perform this operation."
            );
        }
    }
    // Requires the authenticated Host to be online.

    private void requireHostOnline(Room room, Device device) {

        // First verify that the device has the Host role.
        requireHost(device);

        // Then verify that the Host has not temporarily left.
        if (!room.isHostOnline()) {
            throw new RoomOperationConflictException(
                    "The Host is offline. Rejoin the room before performing this operation."
            );
        }
    }
}
