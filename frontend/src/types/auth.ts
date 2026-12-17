export interface Account {
  accountId: string;
  email: string;
  displayName: string;
  status: "ACTIVE" | "PENDING" | "DISABLED" | string;
}

export interface RegisterRequest {
  displayName: string;
  email: string;
  password: string;
}

export interface RegisterResponse {
  accountId: string;
  email: string;
  status: string;
  message: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface EmailVerificationResponse {
  status: string;
  message: string;
}

export interface CsrfTokenResponse {
  token: string;
}
