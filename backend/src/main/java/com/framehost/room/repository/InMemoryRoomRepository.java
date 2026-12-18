package com.framehost.room.repository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Repository;

import com.framehost.room.model.Room;

// Provides thread-safe in-memory storage for rooms.
@Repository
public class InMemoryRoomRepository {

    // Stores rooms using their unique room codes.
    private final ConcurrentHashMap<String, Room> rooms
            = new ConcurrentHashMap<>();

    // Saves a room only when its code is not already present.
    public boolean saveIfAbsent(Room room) {
        return rooms.putIfAbsent(room.roomCode(), room) == null;
    }

    // Finds a room using its code.
    public Optional<Room> findByRoomCode(String roomCode) {
        return Optional.ofNullable(rooms.get(roomCode));
    }

    // Returns the total number of stored rooms.
    public int count() {
        return rooms.size();
    }

    // Returns the number of currently active rooms.
    public long countActiveRooms() {
        return rooms.values()
                .stream()
                .filter(room -> room.isActive())
                .count();
    }

    // Returns a snapshot of all stored rooms.
    public List<Room> findAll() {
        return List.copyOf(rooms.values());
    }

    // Removes a room only if the stored instance is the expected instance.
    public boolean removeIfSame(String roomCode, Room expectedRoom) {
        return rooms.remove(roomCode, expectedRoom);
    }
}
