import type {
  Account,
  CsrfTokenResponse,
  EmailVerificationResponse,
  LoginRequest,
  RegisterRequest,
  RegisterResponse,
} from "../../types/auth";

const API_BASE_URL = "/api";

let csrfToken: string | null = null;
let csrfInitialization: Promise<void> | null = null;

// Preserve the HTTP status for reliable error handling.
export class ApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);

    this.name = "ApiError";
    this.status = status;
  }
}

// Parse backend responses consistently.
async function parseResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    const responseText = await response.text();

    let message = responseText || `Request failed (${response.status})`;

    try {
      const errorBody = JSON.parse(responseText) as {
        message?: string;
        detail?: string;
      };

      message = errorBody.message || errorBody.detail || message;
    } catch {
      // Keep the original response message when it is not JSON.
    }

    throw new ApiError(message, response.status);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return response.json() as Promise<T>;
}

// Initialize or refresh the CSRF token.
// Concurrent callers share the same initialization request.
export function initializeCsrf(forceRefresh = false): Promise<void> {
  if (!forceRefresh && csrfToken) {
    return Promise.resolve();
  }

  if (csrfInitialization) {
    return csrfInitialization;
  }

  csrfInitialization = (async () => {
    const response = await fetch(`${API_BASE_URL}/auth/csrf`, {
      method: "GET",
      credentials: "include",
      cache: "no-store",
    });

    const result = await parseResponse<CsrfTokenResponse>(response);

    if (!result.token) {
      throw new Error("Unable to initialize security token.");
    }

    csrfToken = result.token;
  })().finally(() => {
    csrfInitialization = null;
  });

  return csrfInitialization;
}

// Execute a CSRF-protected request.
// Retry once after refreshing the token if the backend returns 403.
async function fetchWithCsrf(
  url: string,
  init: RequestInit,
): Promise<Response> {
  const headers = new Headers(init.headers);

  await initializeCsrf();

  if (!csrfToken) {
    throw new Error("Security token is unavailable.");
  }

  headers.set("X-CSRF-TOKEN", csrfToken);

  let response = await fetch(url, {
    ...init,
    credentials: "include",
    headers,
  });

  if (response.status !== 403) {
    return response;
  }

  // The CSRF interceptor rejects requests before controller execution.
  // Refresh the token and retry this request only once.
  await initializeCsrf(true);

  if (!csrfToken) {
    throw new Error("Unable to refresh security token.");
  }

  headers.set("X-CSRF-TOKEN", csrfToken);

  response = await fetch(url, {
    ...init,
    credentials: "include",
    headers,
  });

  return response;
}

// Register a new account.
export async function registerAccount(
  request: RegisterRequest,
): Promise<RegisterResponse> {
  const response = await fetchWithCsrf(`${API_BASE_URL}/auth/register`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(request),
  });

  return parseResponse<RegisterResponse>(response);
}

// Authenticate an existing account.
export async function loginAccount(request: LoginRequest): Promise<Account> {
  const response = await fetchWithCsrf(`${API_BASE_URL}/auth/login`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(request),
  });

  return parseResponse<Account>(response);
}

// Restore the account using the HttpOnly session cookie.
export async function getCurrentAccount(): Promise<Account> {
  const response = await fetch(`${API_BASE_URL}/auth/me`, {
    method: "GET",
    credentials: "include",
  });

  return parseResponse<Account>(response);
}

// Log out and revoke the current account session.
export async function logoutAccount(): Promise<void> {
  const response = await fetchWithCsrf(`${API_BASE_URL}/auth/logout`, {
    method: "POST",
  });

  await parseResponse<void>(response);

  csrfToken = null;
}

// Verify an email address using its verification token.
export async function verifyEmail(
  token: string,
): Promise<EmailVerificationResponse> {
  const response = await fetch(
    `${API_BASE_URL}/auth/verify-email?token=${encodeURIComponent(token)}`,
    {
      method: "GET",
      credentials: "include",
    },
  );

  return parseResponse<EmailVerificationResponse>(response);
}
