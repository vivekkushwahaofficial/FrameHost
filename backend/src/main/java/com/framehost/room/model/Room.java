package com.framehost.room.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.framehost.device.Device;
import com.framehost.device.DeviceRole;
import com.framehost.media.model.MediaSession;
import com.framehost.playback.model.PlaybackPermission;
import com.framehost.playback.model.PlaybackState;
import com.framehost.playback.model.PlaybackStatus;
import com.framehost.playback.model.VideoProvider;

// Represents a room and its participating devices.
public class Room {

    // Maximum devices allowed, including the Host.
    public static final int MAX_DEVICES = 10;

    private final String roomCode;
    private final Instant createdAt;

    // Stores the current room lifecycle state.
    private RoomStatus status = RoomStatus.ACTIVE;

    // Records when the room was terminated.
    private Instant endedAt;
    // Host can rejoin within this grace period after intentionally leaving.
    public static final Duration HOST_REJOIN_GRACE_PERIOD
            = Duration.ofMinutes(5);

// Tracks whether the Host is currently connected to the room.
    private boolean hostOnline = true;

// Records when the Host intentionally leaves.
    private Instant hostOfflineAt;

// Records the final time at which the Host may rejoin.
    private Instant hostRejoinDeadline;

    // Stores the current playback state for this room.
    private PlaybackState playbackState;

    // Stores the active local media session for this room.
    private MediaSession mediaSession;

    // Stores public device information.
    private final ConcurrentHashMap<String, Device> devices
            = new ConcurrentHashMap<>();

    // Stores only hashed authentication tokens.
    private final ConcurrentHashMap<String, String> deviceTokenHashes
            = new ConcurrentHashMap<>();
    // Stores permissions separately for each participating device.
    private final ConcurrentHashMap<String, Set<PlaybackPermission>> devicePlaybackPermissions
            = new ConcurrentHashMap<>();

    public Room(String roomCode, Instant createdAt) {
        this.roomCode = roomCode;
        this.createdAt = createdAt;
    }

    public String roomCode() {
        return roomCode;
    }

    public Instant createdAt() {
        return createdAt;
    }

    // Returns the current lifecycle state.
    public synchronized RoomStatus status() {
        return status;
    }

    // Returns the room termination timestamp.
    public synchronized Instant endedAt() {
        return endedAt;
    }

    // Checks whether the room accepts normal operations.
    public synchronized boolean isActive() {
        return status == RoomStatus.ACTIVE;
    }
    // Returns whether the Host is currently online.

    public synchronized boolean isHostOnline() {
        return hostOnline;
    }

    // Returns when the Host intentionally left.
    public synchronized Instant hostOfflineAt() {
        return hostOfflineAt;
    }

    // Returns the Host's rejoin deadline.
    public synchronized Instant hostRejoinDeadline() {
        return hostRejoinDeadline;
    }

    // Marks the Host offline and starts the rejoin grace period.
    public synchronized boolean markHostOffline(Instant offlineAt) {

        if (!isActive()
                || offlineAt == null
                || !hostOnline) {
            return false;
        }

        boolean hostExists = devices.values().stream()
                .anyMatch(device -> device.role() == DeviceRole.HOST);

        if (!hostExists) {
            return false;
        }

        hostOnline = false;
        hostOfflineAt = offlineAt;
        hostRejoinDeadline = offlineAt.plus(HOST_REJOIN_GRACE_PERIOD);

        return true;
    }

    // Restores the original Host within the permitted grace period.
    public synchronized boolean rejoinHost(Instant rejoinAt) {

        if (!isActive()
                || hostOnline
                || rejoinAt == null
                || hostRejoinDeadline == null
                || !rejoinAt.isBefore(hostRejoinDeadline)) {
            return false;
        }

        boolean hostExists = devices.values().stream()
                .anyMatch(device -> device.role() == DeviceRole.HOST);

        if (!hostExists) {
            return false;
        }

        hostOnline = true;
        hostOfflineAt = null;
        hostRejoinDeadline = null;

        return true;
    }

    // Checks whether the Host's rejoin grace period has expired.
    public synchronized boolean isHostRejoinExpired(Instant currentTime) {

        return isActive()
                && !hostOnline
                && hostRejoinDeadline != null
                && currentTime != null
                && !currentTime.isBefore(hostRejoinDeadline);
    }

    // Returns the current playback state.
    public synchronized PlaybackState playbackState() {
        return playbackState;
    }
    // Returns the current local media session.

    public synchronized MediaSession mediaSession() {
        return mediaSession;
    }

// Creates or replaces the room's local media session.
    public synchronized MediaSession createMediaSession(
            String ownerDeviceId,
            String fileName,
            String mimeType,
            long fileSizeBytes
    ) {
        if (!isActive()) {
            throw new IllegalStateException("Room is inactive.");
        }

        Device owner = findDevice(ownerDeviceId);

        if (owner == null || owner.role() != DeviceRole.HOST) {
            throw new IllegalStateException(
                    "Only the Host can create a media session."
            );
        }

        MediaSession newSession = MediaSession.create(
                ownerDeviceId,
                fileName,
                mimeType,
                fileSizeBytes
        );

        mediaSession = newSession;

        return newSession;
    }

    // Clears the active media session.
    public synchronized void clearMediaSession(String requestingDeviceId) {
        if (!isActive()) {
            throw new IllegalStateException("Room is inactive.");
        }

        Device requester = findDevice(requestingDeviceId);

        if (requester == null || requester.role() != DeviceRole.HOST) {
            throw new IllegalStateException(
                    "Only the Host can clear the media session."
            );
        }

        mediaSession = null;
    }

    // Updates playback state and generates a server-controlled version.
    public synchronized PlaybackState updatePlaybackState(
            VideoProvider videoProvider,
            String videoId,
            PlaybackStatus playbackStatus,
            double currentTime,
            double playbackRate
    ) {

        if (!isActive()) {
            throw new IllegalStateException(
                    "Cannot update playback state of an inactive room."
            );
        }

        long nextVersion = playbackState == null
                ? 1
                : playbackState.stateVersion() + 1;

        PlaybackState newState = new PlaybackState(
                videoProvider,
                videoId,
                playbackStatus,
                currentTime,
                playbackRate,
                nextVersion,
                Instant.now()
        );

        playbackState = newState;

        return newState;
    }

    // Ends the room and invalidates all device credentials.
    public synchronized boolean end() {

        if (status != RoomStatus.ACTIVE) {
            return false;
        }

        status = RoomStatus.ENDED;
        endedAt = Instant.now();

        clearLiveRoomData();

        return true;
    }

    // Expires a room after the Host's rejoin grace period.
    public synchronized boolean expire(Instant expirationTime) {

        if (!isHostRejoinExpired(expirationTime)) {
            return false;
        }

        status = RoomStatus.EXPIRED;
        endedAt = expirationTime;

        clearLiveRoomData();

        return true;
    }

    // Removes all live room data and invalidates device credentials.
    private void clearLiveRoomData() {

        deviceTokenHashes.clear();
        devicePlaybackPermissions.clear();

        playbackState = null;
        mediaSession = null;

        devices.clear();

        hostOnline = false;
        hostOfflineAt = null;
        hostRejoinDeadline = null;
    }

    // Retains the original method for internal use and test fixtures.
    public synchronized boolean addDevice(Device device) {

        if (!isActive()
                || device == null
                || devices.size() >= MAX_DEVICES) {
            return false;
        }

        if (devices.containsKey(device.deviceId())) {
            return false;
        }

        devices.put(device.deviceId(), device);

        return true;
    }

    // Adds a device and its authentication token hash atomically.
    public synchronized boolean addDevice(
            Device device,
            String tokenHash
    ) {

        if (!isActive()
                || device == null
                || tokenHash == null
                || tokenHash.isBlank()
                || devices.size() >= MAX_DEVICES) {
            return false;
        }

        if (devices.containsKey(device.deviceId())) {
            return false;
        }

        devices.put(device.deviceId(), device);
        deviceTokenHashes.put(device.deviceId(), tokenHash);

        return true;
    }

    // Finds a device by ID.
    public synchronized Device findDevice(String deviceId) {
        return devices.get(deviceId);
    }

    // Finds a device using its hashed authentication token.
    public synchronized Device findDeviceByTokenHash(String tokenHash) {

        // Ended rooms cannot authenticate devices.
        if (!isActive() || tokenHash == null) {
            return null;
        }

        byte[] suppliedHash
                = tokenHash.getBytes(StandardCharsets.UTF_8);

        for (var entry : deviceTokenHashes.entrySet()) {

            byte[] storedHash
                    = entry.getValue().getBytes(StandardCharsets.UTF_8);

            if (MessageDigest.isEqual(suppliedHash, storedHash)) {
                return devices.get(entry.getKey());
            }
        }

        return null;
    }

    // Removes a device but never allows removal of the Host.
    public synchronized Device removeDevice(String deviceId) {

        if (!isActive()) {
            return null;
        }

        Device device = devices.get(deviceId);

        if (device == null || device.role() == DeviceRole.HOST) {
            return null;
        }

        deviceTokenHashes.remove(deviceId);

        devicePlaybackPermissions.remove(deviceId);

        return devices.remove(deviceId);
    }

    // Allows an authenticated non-Host device to leave.
    public synchronized Device removeOwnDevice(String deviceId) {

        if (!isActive()) {
            return null;
        }

        Device device = devices.get(deviceId);

        if (device == null || device.role() == DeviceRole.HOST) {
            return null;
        }

        // Remove authentication credentials.
        deviceTokenHashes.remove(deviceId);

        // Remove all playback permissions.
        devicePlaybackPermissions.remove(deviceId);

        // Remove the device from the room.
        return devices.remove(deviceId);
    }

    // Replaces the complete permission set for a Follower.
    public synchronized void updatePlaybackPermissions(
            String deviceId,
            Set<PlaybackPermission> permissions
    ) {

        if (!isActive()) {
            throw new IllegalStateException("Room is inactive.");
        }

        Device device = devices.get(deviceId);

        if (device == null) {
            throw new IllegalArgumentException("Device not found.");
        }

        if (device.role() == DeviceRole.HOST) {
            throw new IllegalArgumentException(
                    "Host permissions cannot be modified."
            );
        }

        if (permissions == null) {
            throw new IllegalArgumentException("Permissions are required.");
        }

        if (permissions.isEmpty()) {
            devicePlaybackPermissions.remove(deviceId);
            return;
        }

        devicePlaybackPermissions.put(deviceId, Set.copyOf(permissions));
    }

    // Checks whether a device has a particular permission.
    public synchronized boolean hasPlaybackPermission(
            String deviceId,
            PlaybackPermission permission
    ) {

        if (!isActive() || permission == null) {
            return false;
        }

        Device device = devices.get(deviceId);

        if (device == null) {
            return false;
        }

        // Host always has full playback control.
        if (device.role() == DeviceRole.HOST) {
            return true;
        }

        return devicePlaybackPermissions
                .getOrDefault(deviceId, Set.of())
                .contains(permission);
    }

    // Returns an immutable snapshot of a device's permissions.
    public synchronized Set<PlaybackPermission> getPlaybackPermissions(
            String deviceId
    ) {

        if (!isActive() || !devices.containsKey(deviceId)) {
            return Set.of();
        }

        return devicePlaybackPermissions.getOrDefault(deviceId, Set.of());
    }

    // Returns a snapshot of participating devices.
    public synchronized List<Device> getDevices() {
        return List.copyOf(devices.values());
    }

    // Returns the current number of devices.
    public synchronized int deviceCount() {
        return devices.size();
    }

}
