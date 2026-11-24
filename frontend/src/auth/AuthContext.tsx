import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { api, json, refreshSession, setAccessToken, setSessionLostHandler } from "../api/client";
import type { AuthResponse, User } from "../api/types";

interface AuthState {
  user: User | null;
  ready: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (name: string, email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [ready, setReady] = useState(false);
  const queryClient = useQueryClient();

  const startSession = useCallback((session: AuthResponse) => {
    setAccessToken(session.accessToken);
    setUser(session.user);
  }, []);

  const endSession = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  // On load, the HttpOnly refresh cookie (if any) silently restores the session.
  useEffect(() => {
    setSessionLostHandler(endSession);
    refreshSession().then((session) => {
      if (session) {
        startSession(session);
      }
      setReady(true);
    });
  }, [endSession, startSession]);

  const value = useMemo<AuthState>(
    () => ({
      user,
      ready,
      login: async (email, password) =>
        startSession(await api<AuthResponse>("/api/v1/auth/login", { method: "POST", body: json({ email, password }) })),
      register: async (name, email, password) =>
        startSession(
          await api<AuthResponse>("/api/v1/auth/register", { method: "POST", body: json({ name, email, password }) }),
        ),
      logout: async () => {
        await api<void>("/api/v1/auth/logout", { method: "POST" }).catch(() => undefined);
        endSession();
      },
    }),
    [user, ready, startSession, endSession],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error("useAuth must be used inside AuthProvider");
  }
  return ctx;
}
