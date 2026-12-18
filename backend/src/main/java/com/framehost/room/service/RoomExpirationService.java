package com.framehost.room.service;

import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.framehost.room.model.Room;
import com.framehost.room.repository.InMemoryRoomRepository;

// Automatically expires rooms after the Host rejoin grace period.
@Service
public class RoomExpirationService {

    private final InMemoryRoomRepository roomRepository;

    // Constructor injection.
    public RoomExpirationService(InMemoryRoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    // Checks for expired rooms every five seconds.
    @Scheduled(fixedDelay = 5000)
    public void expireRooms() {
        expireRooms(Instant.now());
    }

    // Package-private method allows deterministic testing.
    void expireRooms(Instant currentTime) {

        // Inspect a snapshot of all stored rooms.
        for (Room room : roomRepository.findAll()) {

            // Synchronize with Host rejoin operations.
            synchronized (room) {

                // Expire only after the Host's deadline.
                if (room.expire(currentTime)) {

                    // Remove only the same room instance.
                    roomRepository.removeIfSame(
                            room.roomCode(),
                            room
                    );
                }
            }
        }
    }
}
