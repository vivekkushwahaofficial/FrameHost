import type { DeviceRole } from "../../types/room";

// The original Host session required to rejoin the same room.
export interface HostRejoinSession {
  roomCode: string;
  deviceId: string;
  deviceName: string;
  deviceToken: string;
  role: DeviceRole;
  deviceCount: number;
  maxDevices: number;
}

// Five-minute Host rejoin window.
const REJOIN_WINDOW_MS = 5 * 60 * 1000;

// Storage key for the temporary Host session.
const STORAGE_KEY = "framehost.host-rejoin";

// Save the Host session with its expiration time.
export function saveHostRejoinSession(session: HostRejoinSession): void {
  if (session.role !== "HOST") {
    throw new Error("Only the Host session can be saved for rejoining.");
  }

  const storedData = {
    session,
    expiresAt: Date.now() + REJOIN_WINDOW_MS,
  };

  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(storedData));
}

// Retrieve the Host session if the rejoin window is still valid.
export function getHostRejoinSession(): HostRejoinSession | null {
  const storedValue = sessionStorage.getItem(STORAGE_KEY);

  if (!storedValue) {
    return null;
  }

  try {
    const storedData = JSON.parse(storedValue) as {
      session?: HostRejoinSession;
      expiresAt?: number;
    };

    // Remove expired or invalid session data.
    if (
      !storedData.session ||
      typeof storedData.expiresAt !== "number" ||
      Date.now() >= storedData.expiresAt ||
      storedData.session.role !== "HOST" ||
      !storedData.session.roomCode ||
      !storedData.session.deviceId ||
      !storedData.session.deviceToken
    ) {
      clearHostRejoinSession();
      return null;
    }

    return storedData.session;
  } catch {
    clearHostRejoinSession();
    return null;
  }
}

// Remove the saved Host session.
export function clearHostRejoinSession(): void {
  sessionStorage.removeItem(STORAGE_KEY);
}
