import { create } from "zustand";
import { parseJwt } from "../utils/jwt";

const AUTH_TOKEN_KEY = "banking_auth_token";

function readTokenFromSession(): string | null {
  if (typeof window === "undefined") {
    return null;
  }
  return sessionStorage.getItem(AUTH_TOKEN_KEY);
}

function writeTokenToSession(token: string | null) {
  if (typeof window === "undefined") {
    return;
  }
  if (token) {
    sessionStorage.setItem(AUTH_TOKEN_KEY, token);
    return;
  }
  sessionStorage.removeItem(AUTH_TOKEN_KEY);
}

const initialToken = readTokenFromSession();
const initialPayload = initialToken ? parseJwt(initialToken) : {};

interface AuthState {
  token: string | null;
  userId: string | null;
  email: string | null;
  login: (token: string) => void;
  logout: () => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  token: initialToken,
  userId: initialPayload.sub ?? null,
  email: initialPayload.email ?? null,
  login: (token) => {
    const payload = parseJwt(token);
    writeTokenToSession(token);
    set({ token, userId: payload.sub ?? null, email: payload.email ?? null });
  },
  logout: () => {
    writeTokenToSession(null);
    set({ token: null, userId: null, email: null });
  },
}));

