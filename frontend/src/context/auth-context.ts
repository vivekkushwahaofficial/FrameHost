import { createContext } from "react";

import type { Account, LoginRequest } from "../types/auth";

export type AuthStatus =
  | "LOADING"
  | "AUTHENTICATED"
  | "UNAUTHENTICATED"
  | "ERROR";

export interface AuthContextValue {
  account: Account | null;
  authStatus: AuthStatus;
  authError: string | null;
  isLoading: boolean;
  isAuthenticated: boolean;
  login: (request: LoginRequest) => Promise<void>;
  logout: () => Promise<void>;
  refreshAccount: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | undefined>(
  undefined,
);
