package com.framehost.room;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.framehost.analytics.service.AnalyticsService;
import com.framehost.common.AuthenticationException;
import com.framehost.common.AuthorizationException;
import com.framehost.device.Device;
import com.framehost.device.DeviceRole;
import com.framehost.device.dto.DeviceManagementResponse;
import com.framehost.device.dto.DeviceResponse;
import com.framehost.device.service.DeviceAuthenticationService;
import com.framehost.device.service.DeviceNotFoundException;
import com.framehost.device.service.DeviceTokenService;
import com.framehost.media.model.MediaSession;
import com.framehost.room.dto.CreateMediaSessionRequest;
import com.framehost.room.model.Room;
import com.framehost.room.repository.InMemoryRoomRepository;
import com.framehost.room.service.RoomCodeGenerator;
import com.framehost.room.service.RoomOperationConflictException;
import com.framehost.room.service.RoomService;

class RoomServiceDeviceManagementTest {

    private static final String ROOM_CODE = "ABC123";
    private static final String HOST_TOKEN = "test-host-token";
    private static final String FOLLOWER_TOKEN = "test-follower-token";
    private static final String INVALID_TOKEN = "invalid-token";

    private InMemoryRoomRepository repository;
    private RoomService roomService;
    private DeviceTokenService tokenService;
    private Room room;

    private Device host;
    private Device follower;

    private String hostAuthorization;
    private String followerAuthorization;

    // JUnit invokes this method automatically before every test.
    @BeforeEach
    public void initializeTestData() {

        repository = mock(InMemoryRoomRepository.class);

        tokenService = new DeviceTokenService();

        DeviceAuthenticationService authenticationService
                = new DeviceAuthenticationService(tokenService);

        room = new Room(ROOM_CODE, Instant.now());

        host = new Device(
                UUID.randomUUID().toString(),
                "Host",
                DeviceRole.HOST,
                Instant.now()
        );

        follower = new Device(
                UUID.randomUUID().toString(),
                "Laptop",
                DeviceRole.FOLLOWER,
                Instant.now()
        );

        room.addDevice(host, tokenService.hashToken(HOST_TOKEN));
        room.addDevice(follower, tokenService.hashToken(FOLLOWER_TOKEN));

        when(repository.findByRoomCode(ROOM_CODE))
                .thenReturn(Optional.of(room));

        roomService = new RoomService(
                repository,
                mock(RoomCodeGenerator.class),
                tokenService,
                authenticationService,
                mock(AnalyticsService.class)
        );

        hostAuthorization = "Bearer " + HOST_TOKEN;
        followerAuthorization = "Bearer " + FOLLOWER_TOKEN;
    }

    // Reusable helper: verifies that the expected exception is thrown.
    private static <T extends Throwable> void assertThrowsAndVerify(
            Class<T> expectedType,
            Executable executable
    ) {
        T exception = assertThrows(expectedType, executable);
        assertNotNull(exception);
    }

    @Test
    void shouldAllowHostToViewDeviceList() {

        List<DeviceResponse> devices = roomService.getDevices(
                ROOM_CODE,
                hostAuthorization
        );

        assertEquals(2, devices.size());
        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldRejectFollowerWhenViewingDeviceList() {

        assertThrowsAndVerify(
                AuthorizationException.class,
                () -> roomService.getDevices(
                        ROOM_CODE,
                        followerAuthorization
                )
        );
    }

    @Test
    void shouldRejectMissingAuthenticationToken() {

        assertThrowsAndVerify(
                AuthenticationException.class,
                () -> roomService.getDevices(ROOM_CODE, null)
        );
    }

    @Test
    void shouldRejectInvalidAuthenticationToken() {

        assertThrowsAndVerify(
                AuthenticationException.class,
                () -> roomService.getDevices(
                        ROOM_CODE,
                        "Bearer " + INVALID_TOKEN
                )
        );
    }

    @Test
    void shouldAllowFollowerToLeaveRoom() {

        DeviceManagementResponse response = roomService.leaveRoom(
                ROOM_CODE,
                followerAuthorization
        );

        assertEquals(follower.deviceId(), response.deviceId());
        assertEquals(1, response.deviceCount());
        assertEquals(1, room.deviceCount());
    }

    @Test
    void shouldAllowHostToLeaveTemporarily() {

        DeviceManagementResponse response = roomService.leaveRoom(
                ROOM_CODE,
                hostAuthorization
        );

        assertEquals(host.deviceId(), response.deviceId());
        assertEquals(2, response.deviceCount());

        assertEquals(2, room.deviceCount());
        assertFalse(room.isHostOnline());

        assertNotNull(room.hostOfflineAt());
        assertNotNull(room.hostRejoinDeadline());

        // Original Host credentials remain valid.
        assertNotNull(
                room.findDeviceByTokenHash(
                        tokenService.hashToken(HOST_TOKEN)
                )
        );

        // Follower remains in the room.
        assertNotNull(room.findDevice(follower.deviceId()));
    }

    @Test
    void shouldAllowOriginalHostToRejoin() {

        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        var response = roomService.rejoinHost(
                ROOM_CODE,
                hostAuthorization
        );

        assertEquals(ROOM_CODE, response.roomCode());
        assertEquals(host.deviceId(), response.deviceId());
        assertEquals(DeviceRole.HOST, response.role());

        assertTrue(room.isHostOnline());
        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldRejectFollowerAttemptingHostRejoin() {

        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        assertThrowsAndVerify(
                AuthorizationException.class,
                () -> roomService.rejoinHost(
                        ROOM_CODE,
                        followerAuthorization
                )
        );

        assertFalse(room.isHostOnline());
    }

    @Test
    void shouldRejectHostRejoinAfterGracePeriod() {

        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        Instant deadline = room.hostRejoinDeadline();

        assertFalse(room.rejoinHost(deadline));
        assertFalse(room.isHostOnline());
    }

    @Test
    void shouldAllowHostToRemoveFollower() {

        DeviceManagementResponse response = roomService.removeDevice(
                ROOM_CODE,
                follower.deviceId(),
                hostAuthorization
        );

        assertEquals(follower.deviceId(), response.deviceId());
        assertEquals(1, response.deviceCount());
        assertEquals(1, room.deviceCount());
    }

    @Test
    void shouldRejectFollowerRemovingAnotherDevice() {

        assertThrowsAndVerify(
                AuthorizationException.class,
                () -> roomService.removeDevice(
                        ROOM_CODE,
                        host.deviceId(),
                        followerAuthorization
                )
        );

        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldRejectHostRemovingItself() {

        assertThrowsAndVerify(
                RoomOperationConflictException.class,
                () -> roomService.removeDevice(
                        ROOM_CODE,
                        host.deviceId(),
                        hostAuthorization
                )
        );

        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldReturnNotFoundWhenTargetDeviceDoesNotExist() {

        assertThrowsAndVerify(
                DeviceNotFoundException.class,
                () -> roomService.removeDevice(
                        ROOM_CODE,
                        "unknown-device",
                        hostAuthorization
                )
        );
    }

    @Test
    void shouldRevokeTokenAfterFollowerLeaves() {

        roomService.leaveRoom(ROOM_CODE, followerAuthorization);

        assertThrowsAndVerify(
                AuthenticationException.class,
                () -> roomService.getDevices(
                        ROOM_CODE,
                        followerAuthorization
                )
        );
    }

    @Test
    void shouldRevokeTokenAfterHostRemovesFollower() {

        roomService.removeDevice(
                ROOM_CODE,
                follower.deviceId(),
                hostAuthorization
        );

        assertThrowsAndVerify(
                AuthenticationException.class,
                () -> roomService.leaveRoom(
                        ROOM_CODE,
                        followerAuthorization
                )
        );
    }

    @Test
    void shouldRejectHostDeviceListRequestWhenHostIsOffline() {

        // Host intentionally leaves the room.
        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        // Offline Host cannot view devices.
        assertThrowsAndVerify(
                RoomOperationConflictException.class,
                () -> roomService.getDevices(
                        ROOM_CODE,
                        hostAuthorization
                )
        );
    }

    @Test
    void shouldRejectHostDeviceRemovalWhenHostIsOffline() {

        // Host intentionally leaves the room.
        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        // Offline Host cannot remove a Follower.
        assertThrowsAndVerify(
                RoomOperationConflictException.class,
                () -> roomService.removeDevice(
                        ROOM_CODE,
                        follower.deviceId(),
                        hostAuthorization
                )
        );

        // Follower remains in the room.
        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldRejectMediaSessionCreationWhenHostIsOffline() {

        // Prepare valid media metadata.
        CreateMediaSessionRequest request
                = new CreateMediaSessionRequest(
                        "lesson.mp4",
                        "video/mp4",
                        1024L
                );

        // Host leaves temporarily.
        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        // Offline Host cannot create a media session.
        assertThrowsAndVerify(
                RoomOperationConflictException.class,
                () -> roomService.createMediaSession(
                        ROOM_CODE,
                        request,
                        hostAuthorization
                )
        );

        // No media session should be created.
        assertNull(room.mediaSession());
    }

    @Test
    void shouldRejectMediaSessionClearingWhenHostIsOffline() {

        // Create a media session while Host is online.
        CreateMediaSessionRequest request
                = new CreateMediaSessionRequest(
                        "lesson.mp4",
                        "video/mp4",
                        1024L
                );

        roomService.createMediaSession(
                ROOM_CODE,
                request,
                hostAuthorization
        );

        MediaSession existingSession = room.mediaSession();

        // Host leaves temporarily.
        roomService.leaveRoom(ROOM_CODE, hostAuthorization);

        // Offline Host cannot clear the session.
        assertThrowsAndVerify(
                RoomOperationConflictException.class,
                () -> roomService.clearMediaSession(
                        ROOM_CODE,
                        hostAuthorization
                )
        );

        // Existing session remains unchanged.
        assertEquals(existingSession, room.mediaSession());
    }

}
