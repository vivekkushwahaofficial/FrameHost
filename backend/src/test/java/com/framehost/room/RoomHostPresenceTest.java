package com.framehost.room;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.framehost.device.Device;
import com.framehost.device.DeviceRole;
import com.framehost.room.model.Room;
import com.framehost.room.model.RoomStatus;

class RoomHostPresenceTest {

    private Room room;
    private Instant startTime;

    @BeforeEach
    public void setUp() {
        startTime = Instant.parse("2026-12-18T10:00:00Z");

        room = new Room("ABC123", startTime);

        Device host = new Device(
                UUID.randomUUID().toString(),
                "Host",
                DeviceRole.HOST,
                startTime
        );

        Device follower = new Device(
                UUID.randomUUID().toString(),
                "Follower",
                DeviceRole.FOLLOWER,
                startTime
        );

        room.addDevice(host, "host-token-hash");
        room.addDevice(follower, "follower-token-hash");
    }

    @Test
    void shouldInitiallyHaveHostOnline() {
        assertTrue(room.isHostOnline());
        assertNull(room.hostOfflineAt());
        assertNull(room.hostRejoinDeadline());
    }

    @Test
    void shouldMarkHostOfflineAndSetFiveMinuteDeadline() {
        assertTrue(room.markHostOffline(startTime));

        assertFalse(room.isHostOnline());
        assertEquals(startTime, room.hostOfflineAt());

        assertEquals(
                startTime.plus(Duration.ofMinutes(5)),
                room.hostRejoinDeadline()
        );
    }

    @Test
    void shouldAllowHostToRejoinWithinGracePeriod() {
        room.markHostOffline(startTime);

        Instant rejoinTime = startTime.plus(Duration.ofMinutes(4));

        assertTrue(room.rejoinHost(rejoinTime));
        assertTrue(room.isHostOnline());

        assertNull(room.hostOfflineAt());
        assertNull(room.hostRejoinDeadline());
    }

    @Test
    void shouldRejectHostRejoinAtExactDeadline() {
        room.markHostOffline(startTime);

        Instant deadline = startTime.plus(Duration.ofMinutes(5));

        assertFalse(room.rejoinHost(deadline));
        assertFalse(room.isHostOnline());
    }

    @Test
    void shouldDetectExpiredHostGracePeriod() {
        room.markHostOffline(startTime);

        assertFalse(
                room.isHostRejoinExpired(startTime.plus(Duration.ofMinutes(4)))
        );

        assertTrue(
                room.isHostRejoinExpired(startTime.plus(Duration.ofMinutes(5)))
        );
    }

    @Test
    void shouldExpireRoomAndClearAllLiveData() {
        room.markHostOffline(startTime);

        Instant expirationTime = startTime.plus(Duration.ofMinutes(5));

        assertTrue(room.expire(expirationTime));

        assertEquals(RoomStatus.EXPIRED, room.status());
        assertFalse(room.isActive());

        assertEquals(expirationTime, room.endedAt());

        assertEquals(0, room.deviceCount());
        assertNull(room.playbackState());
        assertNull(room.mediaSession());
        assertFalse(room.isHostOnline());
    }

    @Test
    void shouldPreserveRoomDataWhenHostLeaves() {
        room.markHostOffline(startTime);

        assertTrue(room.isActive());
        assertEquals(2, room.deviceCount());

        assertNotNull(room.findDeviceByTokenHash("host-token-hash"));
        assertNotNull(room.findDeviceByTokenHash("follower-token-hash"));
    }

    @Test
    void shouldRejectRepeatedHostLeave() {
        assertTrue(room.markHostOffline(startTime));

        assertFalse(
                room.markHostOffline(startTime.plusSeconds(10))
        );
    }

    @Test
    void shouldNotExpireRoomBeforeDeadline() {
        room.markHostOffline(startTime);

        assertFalse(room.expire(startTime.plus(Duration.ofMinutes(4))));

        assertEquals(RoomStatus.ACTIVE, room.status());
        assertEquals(2, room.deviceCount());
    }

    @Test
    void shouldClearDevicesWhenRoomEnds() {
        assertTrue(room.end());

        assertEquals(RoomStatus.ENDED, room.status());
        assertEquals(0, room.deviceCount());
        assertFalse(room.isHostOnline());
    }
}
