export interface AnalyticsStats {
  totalVisitors: number;
  activeVisitors: number;
  dailyUniqueVisitors: number;
  totalRoomsCreated: number;
  activeRooms: number;
}

// Use the same-origin API proxy.
const API_BASE_URL = "/api";

export async function getAnalyticsStats(): Promise<AnalyticsStats> {
  const response = await fetch(`${API_BASE_URL}/analytics/stats`, {
    method: "GET",
    headers: {
      Accept: "application/json",
    },
    credentials: "include",
  });

  if (!response.ok) {
    throw new Error("Unable to load FrameHost statistics.");
  }

  return response.json() as Promise<AnalyticsStats>;
}

export async function sendAnalyticsHeartbeat(visitorId: string): Promise<void> {
  const response = await fetch(`${API_BASE_URL}/analytics/heartbeat`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Accept: "application/json",
    },
    credentials: "include",
    body: JSON.stringify({ visitorId }),
  });

  if (!response.ok) {
    throw new Error("Unable to record visitor heartbeat.");
  }
}
