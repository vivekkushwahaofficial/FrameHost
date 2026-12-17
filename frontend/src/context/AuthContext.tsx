import { useCallback, useEffect, useState, type ReactNode } from "react";

import type { Account, LoginRequest } from "../types/auth";

import {
  ApiError,
  getCurrentAccount,
  initializeCsrf,
  loginAccount,
  logoutAccount,
} from "../services/api/authApi";

import { AuthContext } from "./auth-context";

interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps) {
  const [account, setAccount] = useState<Account | null>(null);

  const [authStatus, setAuthStatus] = useState<
    "LOADING" | "AUTHENTICATED" | "UNAUTHENTICATED" | "ERROR"
  >("LOADING");

  const [authError, setAuthError] = useState<string | null>(null);

  // Update authentication state based on the actual failure.
  const handleAuthError = useCallback((error: unknown) => {
    if (error instanceof ApiError && error.status === 401) {
      // A 401 response means the session is not authenticated.
      setAccount(null);
      setAuthStatus("UNAUTHENTICATED");
      setAuthError(null);
      return;
    }

    // Network errors and server errors do not prove logout.
    setAuthStatus("ERROR");
    setAuthError(
      error instanceof Error
        ? error.message
        : "Unable to verify your account. Please try again.",
    );
  }, []);

  // Check the current account when requested.
  const refreshAccount = useCallback(async () => {
    setAuthStatus("LOADING");
    setAuthError(null);

    try {
      await initializeCsrf();

      const currentAccount = await getCurrentAccount();

      setAccount(currentAccount);
      setAuthStatus("AUTHENTICATED");
    } catch (error) {
      handleAuthError(error);
    }
  }, [handleAuthError]);

  // Restore an existing account session when the application starts.
  useEffect(() => {
    let active = true;

    async function restoreSession() {
      try {
        await initializeCsrf();

        const currentAccount = await getCurrentAccount();

        if (active) {
          setAccount(currentAccount);
          setAuthStatus("AUTHENTICATED");
          setAuthError(null);
        }
      } catch (error) {
        if (active) {
          handleAuthError(error);
        }
      }
    }

    void restoreSession();

    return () => {
      active = false;
    };
  }, [handleAuthError]);

  // Log in using the backend authentication API.
  const login = useCallback(async (request: LoginRequest) => {
    const authenticatedAccount = await loginAccount(request);

    setAccount(authenticatedAccount);
    setAuthStatus("AUTHENTICATED");
    setAuthError(null);
  }, []);

  // Clear the local account only after the backend confirms logout.
  const logout = useCallback(async () => {
    try {
      await logoutAccount();

      setAccount(null);
      setAuthStatus("UNAUTHENTICATED");
      setAuthError(null);
    } catch (error) {
      // Preserve the existing account if logout cannot be confirmed.
      setAuthStatus("ERROR");
      setAuthError(
        error instanceof Error
          ? error.message
          : "Unable to log out. Please try again.",
      );

      throw error;
    }
  }, []);

  return (
    <AuthContext.Provider
      value={{
        account,
        authStatus,
        authError,
        isLoading: authStatus === "LOADING",
        isAuthenticated: account !== null,
        login,
        logout,
        refreshAccount,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
