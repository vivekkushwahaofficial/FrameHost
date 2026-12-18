package com.framehost.room.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.framehost.device.Device;
import com.framehost.device.DeviceRole;
import com.framehost.room.model.Room;
import com.framehost.room.model.RoomStatus;
import com.framehost.room.repository.InMemoryRoomRepository;

class RoomExpirationServiceTest {

    private InMemoryRoomRepository repository;
    private RoomExpirationService expirationService;

    private Instant startTime;

    @BeforeEach
    public void setUp() {
        repository = new InMemoryRoomRepository();
        expirationService = new RoomExpirationService(repository);

        startTime = Instant.parse("2026-12-18T10:00:00Z");
    }

    private Room createRoom(String roomCode) {
        Room room = new Room(roomCode, startTime);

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

        assertTrue(room.addDevice(host, "host-token-hash"));
        assertTrue(room.addDevice(follower, "follower-token-hash"));

        assertTrue(repository.saveIfAbsent(room));

        return room;
    }

    @Test
    void shouldExpireAndRemoveRoomAfterHostGracePeriod() {
        // Arrange
        Room room = createRoom("ROOM001");
        assertTrue(room.markHostOffline(startTime));

        Instant expirationTime = startTime.plus(Duration.ofMinutes(5));

        // Act
        expirationService.expireRooms(expirationTime);

        // Assert
        assertEquals(RoomStatus.EXPIRED, room.status());
        assertFalse(room.isActive());
        assertEquals(expirationTime, room.endedAt());

        assertNull(repository.findByRoomCode("ROOM001").orElse(null));
        assertEquals(0, repository.count());
    }

    @Test
    void shouldKeepRoomWhenHostGracePeriodHasNotExpired() {
        // Arrange
        Room room = createRoom("ROOM002");
        assertTrue(room.markHostOffline(startTime));

        Instant beforeDeadline = startTime.plus(Duration.ofMinutes(4));

        // Act
        expirationService.expireRooms(beforeDeadline);

        // Assert
        assertEquals(RoomStatus.ACTIVE, room.status());
        assertEquals(2, room.deviceCount());

        assertTrue(repository.findByRoomCode("ROOM002").isPresent());
        assertEquals(1, repository.count());
    }

    @Test
    void shouldNotExpireRoomWhenHostHasRejoined() {
        // Arrange
        Room room = createRoom("ROOM003");
        assertTrue(room.markHostOffline(startTime));

        Instant rejoinTime = startTime.plus(Duration.ofMinutes(4));

        assertTrue(room.rejoinHost(rejoinTime));

        // Act
        expirationService.expireRooms(
                startTime.plus(Duration.ofMinutes(6))
        );

        // Assert
        assertEquals(RoomStatus.ACTIVE, room.status());
        assertTrue(room.isHostOnline());

        assertTrue(repository.findByRoomCode("ROOM003").isPresent());
    }

    @Test
    void shouldNotExpireRoomThatWasExplicitlyEnded() {
        // Arrange
        Room room = createRoom("ROOM004");
        assertTrue(room.end());

        // Act
        expirationService.expireRooms(
                startTime.plus(Duration.ofMinutes(10))
        );

        // Assert
        assertEquals(RoomStatus.ENDED, room.status());
        assertTrue(repository.findByRoomCode("ROOM004").isPresent());
    }

    @Test
    void shouldNotExpireRoomBeforeHostLeaves() {
        // Arrange
        Room room = createRoom("ROOM005");

        // Act
        expirationService.expireRooms(
                startTime.plus(Duration.ofMinutes(10))
        );

        // Assert
        assertEquals(RoomStatus.ACTIVE, room.status());
        assertTrue(room.isHostOnline());

        assertTrue(repository.findByRoomCode("ROOM005").isPresent());
    }
}
