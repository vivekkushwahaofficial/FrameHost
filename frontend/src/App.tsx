import { useEffect, useState } from "react";

import Navbar from "./components/layout/Navbar";
import Footer from "./components/layout/Footer";
import StatsPage from "./pages/StatsPage";
import LoginPage from "./pages/auth/LoginPage";
import RegisterPage from "./pages/auth/RegisterPage";
import VerifyEmailPage from "./pages/auth/VerifyEmailPage";
import Hero from "./components/landing/Hero";
import HowItWorks from "./components/landing/HowItWorks";
import DeviceRoles from "./components/landing/DeviceRoles";
import LocalMediaPlayer from "./components/player/LocalMediaPlayer";
import type { MediaProvider } from "./types/media";

import RoomAccess from "./components/room/RoomAccess";
import RoomSession from "./components/room/RoomSession";
import YouTubePlayer from "./components/player/YouTubePlayer";

import { usePlaybackSync } from "./hooks/usePlaybackSync";

import {
  createRoom as createRoomRequest,
  joinRoom as joinRoomRequest,
  leaveRoom,
  endRoom,
  getRoomDevices,
  rejoinHost,
  updatePlaybackPermissions,
} from "./services/api/roomApi";

import {
  getHostRejoinSession,
  saveHostRejoinSession,
  clearHostRejoinSession,
} from "./services/storage/hostRejoinStorage";

import type { HostRejoinSession } from "./services/storage/hostRejoinStorage";
import type { DeviceRole, DeviceResponse } from "./types/room";
import type { PlaybackPermission } from "./types/playbackPermissions";

// Available room access modes.
type AccessMode = "CREATE" | "JOIN";

// Stores the authenticated room session.
interface RoomSessionData {
  roomCode: string;
  deviceId: string;
  deviceName: string;
  deviceToken: string;
  role: DeviceRole;
  deviceCount: number;
  maxDevices: number;
}

function FrameHostApp() {
  const [accessMode, setAccessMode] = useState<AccessMode | null>(null);

  const [roomSession, setRoomSession] = useState<RoomSessionData | null>(null);
  // Preserve the Host session while temporarily outside the room.
  const [pendingHostSession, setPendingHostSession] =
    useState<HostRejoinSession | null>(() => getHostRejoinSession());

  const [devices, setDevices] = useState<DeviceResponse[]>([]);

  const [loading, setLoading] = useState(false);

  const [error, setError] = useState<string | null>(null);

  // Tracks which device's permissions are currently being updated.
  const [updatingDeviceId, setUpdatingDeviceId] = useState<string | null>(null);

  // Select the playback provider.
  const [playerMode, setPlayerMode] = useState<MediaProvider>("YOUTUBE");

  // Automatically scroll to the room access form when opened.
  useEffect(() => {
    if (!accessMode) return;

    document.getElementById("room-access")?.scrollIntoView({
      behavior: "smooth",
      block: "center",
    });
  }, [accessMode]);

  // Extract primitive values for stable effect dependencies.
  const currentRoomCode = roomSession?.roomCode ?? "";
  const currentDeviceToken = roomSession?.deviceToken ?? "";
  const isHost = roomSession?.role === "HOST";

  // Manage the authenticated WebSocket connection.
  const playbackSync = usePlaybackSync({
    roomCode: currentRoomCode,
    deviceToken: currentDeviceToken,
    deviceRole: roomSession?.role ?? "FOLLOWER",
    enabled: roomSession !== null,
  });

  // Fetch and periodically refresh the device list for the Host.
  useEffect(() => {
    if (!isHost || !currentRoomCode || !currentDeviceToken) {
      return;
    }

    let isActive = true;

    const fetchDevices = async () => {
      try {
        const response = await getRoomDevices(
          currentRoomCode,
          currentDeviceToken,
        );

        if (!isActive) return;

        setDevices(response);

        // Synchronize the displayed device count.
        setRoomSession((currentSession) => {
          if (!currentSession || currentSession.roomCode !== currentRoomCode) {
            return currentSession;
          }

          return {
            ...currentSession,
            deviceCount: response.length,
          };
        });
      } catch (err) {
        if (!isActive) return;

        console.error("Unable to refresh room devices:", err);
      }
    };

    // Fetch devices immediately.
    void fetchDevices();

    // Refresh the list every five seconds.
    const intervalId = window.setInterval(() => {
      void fetchDevices();
    }, 5000);

    // Clean up the interval when the room changes or component unmounts.
    return () => {
      isActive = false;
      window.clearInterval(intervalId);
    };
  }, [isHost, currentRoomCode, currentDeviceToken]);

  // Create a new room.
  async function handleCreateRoom() {
    setLoading(true);
    setError(null);

    try {
      const response = await createRoomRequest();

      setDevices([]);

      setRoomSession({
        roomCode: response.roomCode,
        deviceId: response.hostDeviceId,
        deviceName: "Host",
        deviceToken: response.deviceToken,
        role: response.role,
        deviceCount: response.deviceCount,
        maxDevices: response.maxDevices,
      });

      setAccessMode(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to create room.");
    } finally {
      setLoading(false);
    }
  }

  // Join an existing room.
  async function handleJoinRoom(roomCode: string, deviceName: string) {
    setLoading(true);
    setError(null);

    try {
      const response = await joinRoomRequest(roomCode, {
        deviceName,
      });

      setDevices([]);

      setRoomSession({
        roomCode: response.roomCode,
        deviceId: response.deviceId,
        deviceName: response.deviceName,
        deviceToken: response.deviceToken,
        role: response.role,
        deviceCount: response.deviceCount,
        maxDevices: response.maxDevices,
      });

      setAccessMode(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to join room.");
    } finally {
      setLoading(false);
    }
  }

  // Update playback permissions for a specific Follower.
  async function handleUpdatePermissions(
    deviceId: string,
    permissions: PlaybackPermission[],
  ) {
    // Only the Host can manage playback permissions.
    if (!roomSession || roomSession.role !== "HOST") {
      return;
    }

    setUpdatingDeviceId(deviceId);
    setError(null);

    try {
      // Save permissions through the backend API.
      const response = await updatePlaybackPermissions(
        roomSession.roomCode,
        deviceId,
        roomSession.deviceToken,
        permissions,
      );

      // Update the device list using the backend response.
      setDevices((currentDevices) =>
        currentDevices.map((device) =>
          device.deviceId === deviceId
            ? {
                ...device,
                permissions: response.permissions,
              }
            : device,
        ),
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to update playback permissions.",
      );
    } finally {
      setUpdatingDeviceId(null);
    }
  }

  // Leave the room without ending it when this device is the Host.
  async function handleLeaveRoom() {
    if (!roomSession) return;

    setLoading(true);
    setError(null);

    try {
      await leaveRoom(roomSession.roomCode, roomSession.deviceToken);

      if (roomSession.role === "HOST") {
        // Preserve the original Host identity for rejoining.
        saveHostRejoinSession(roomSession);
        setPendingHostSession(roomSession);
      }

      setDevices([]);
      setRoomSession(null);
      setAccessMode(null);
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Unable to leave the room.",
      );
    } finally {
      setLoading(false);
    }
  }
  // Permanently end the live room.
  async function handleEndRoom() {
    if (!roomSession || roomSession.role !== "HOST") return;

    setLoading(true);
    setError(null);

    try {
      await endRoom(roomSession.roomCode, roomSession.deviceToken);

      clearHostRejoinSession();
      setPendingHostSession(null);
      setDevices([]);
      setRoomSession(null);
      setAccessMode(null);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to end the room.");
    } finally {
      setLoading(false);
    }
  }
  // Rejoin the same room using the original Host device token.
  async function handleRejoinRoom() {
    const savedSession = getHostRejoinSession();

    if (!savedSession) {
      setPendingHostSession(null);
      setError("Your Host rejoin period has expired.");
      return;
    }

    setLoading(true);
    setError(null);

    try {
      const response = await rejoinHost(
        savedSession.roomCode,
        savedSession.deviceToken,
      );

      clearHostRejoinSession();
      setPendingHostSession(null);
      setDevices([]);

      setRoomSession({
        ...savedSession,
        roomCode: response.roomCode,
        deviceId: response.deviceId,
        deviceName: response.deviceName,
        role: response.role,
        deviceCount: response.deviceCount,
        maxDevices: response.maxDevices,
      });

      setAccessMode(null);
    } catch (err) {
      setError(
        err instanceof Error ? err.message : "Unable to rejoin the room.",
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <>
      <Navbar isRoomActive={roomSession !== null} />

      <main>
        {roomSession ? (
          <>
            <RoomSession
              roomCode={roomSession.roomCode}
              deviceName={roomSession.deviceName}
              role={roomSession.role}
              deviceCount={roomSession.deviceCount}
              maxDevices={roomSession.maxDevices}
              devices={devices}
              connectionStatus={playbackSync.connectionStatus}
              canManagePermissions={isHost}
              updatingDeviceId={updatingDeviceId}
              onUpdatePermissions={handleUpdatePermissions}
              onLeave={() => void handleLeaveRoom()}
              onEnd={() => void handleEndRoom()}
            />

            {error && (
              <p
                className="mx-auto mt-4 max-w-7xl px-6 text-sm text-red-600"
                role="alert"
              >
                {error}
              </p>
            )}

            {/* Player provider selection */}
            <section className="mx-auto mt-8 w-full max-w-5xl px-4 sm:px-6">
              <div className="flex flex-wrap gap-3">
                <button
                  type="button"
                  onClick={() => setPlayerMode("YOUTUBE")}
                  aria-pressed={playerMode === "YOUTUBE"}
                  className={`rounded-xl px-5 py-3 text-sm font-semibold transition-colors ${
                    playerMode === "YOUTUBE"
                      ? "bg-blue-600 text-white"
                      : "border border-gray-300 text-gray-700 hover:bg-gray-100 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
                  }`}
                >
                  YouTube
                </button>

                <button
                  type="button"
                  onClick={() => setPlayerMode("LOCAL")}
                  aria-pressed={playerMode === "LOCAL"}
                  className={`rounded-xl px-5 py-3 text-sm font-semibold transition-colors ${
                    playerMode === "LOCAL"
                      ? "bg-blue-600 text-white"
                      : "border border-gray-300 text-gray-700 hover:bg-gray-100 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
                  }`}
                >
                  Local Video
                </button>
              </div>
            </section>

            {/* Render the selected player */}
            {playerMode === "YOUTUBE" ? (
              <YouTubePlayer
                onLocalPlaybackEvent={playbackSync.onLocalPlaybackEvent}
                remoteState={playbackSync.remoteState}
                connectionStatus={playbackSync.connectionStatus}
                syncError={playbackSync.error}
              />
            ) : (
              <LocalMediaPlayer />
            )}
          </>
        ) : (
          <>
            {pendingHostSession && (
              <section className="mx-auto mt-8 w-full max-w-4xl px-4 sm:px-6">
                <div className="rounded-2xl border border-blue-200 bg-blue-50 p-6 dark:border-blue-500/20 dark:bg-blue-500/10">
                  <h2 className="text-lg font-bold text-gray-900 dark:text-slate-100">
                    Your room is waiting
                  </h2>

                  <p className="mt-2 text-sm text-gray-600 dark:text-slate-300">
                    Room code: <strong>{pendingHostSession.roomCode}</strong>
                  </p>

                  <p className="mt-1 text-sm text-gray-600 dark:text-slate-300">
                    Rejoin within five minutes to restore your Host session.
                  </p>

                  <button
                    type="button"
                    disabled={loading}
                    onClick={() => void handleRejoinRoom()}
                    className="mt-4 rounded-xl bg-blue-600 px-5 py-3 text-sm font-semibold text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    {loading ? "Rejoining..." : "Rejoin room"}
                  </button>
                </div>
              </section>
            )}
            <Hero
              onCreateRoom={() => {
                setError(null);
                setAccessMode("CREATE");
              }}
              onJoinRoom={() => {
                setError(null);
                setAccessMode("JOIN");
              }}
            />

            {accessMode && (
              <RoomAccess
                mode={accessMode}
                loading={loading}
                error={error}
                onCreateRoom={handleCreateRoom}
                onJoinRoom={handleJoinRoom}
                onCancel={() => {
                  setAccessMode(null);
                  setError(null);
                }}
              />
            )}

            <HowItWorks />
            <DeviceRoles />
          </>
        )}
      </main>

      <Footer />
    </>
  );
}

function App() {
  const currentPath = window.location.pathname;

  if (currentPath === "/stats") {
    return <StatsPage />;
  }
  if (currentPath === "/login") {
    return (
      <>
        <Navbar />
        <LoginPage />
        <Footer />
      </>
    );
  }

  if (currentPath === "/register") {
    return (
      <>
        <Navbar />
        <RegisterPage />
        <Footer />
      </>
    );
  }

  // Email verification route.
  if (currentPath === "/verify-email") {
    return (
      <>
        <Navbar />
        <VerifyEmailPage />
        <Footer />
      </>
    );
  }

  // Preserve the existing guest application.
  return <FrameHostApp />;
}

export default App;
