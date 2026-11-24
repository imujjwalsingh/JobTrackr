import type { AuthResponse } from "./types";

/** RFC 9457 problem body returned by the backend for every error. */
export interface Problem {
  status: number;
  code?: string;
  detail?: string;
  errors?: { field: string; message: string }[];
  requestId?: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code?: string;
  readonly fieldErrors: { field: string; message: string }[];

  constructor(problem: Problem) {
    super(problem.detail ?? `Request failed (${problem.status})`);
    this.status = problem.status;
    this.code = problem.code;
    this.fieldErrors = problem.errors ?? [];
  }
}

// The access token lives only in memory (never localStorage): an XSS bug can't read it from storage,
// and on reload we get a fresh one from the HttpOnly refresh cookie.
let accessToken: string | null = null;
let refreshInFlight: Promise<AuthResponse | null> | null = null;
let onSessionLost: () => void = () => {};

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export function setSessionLostHandler(handler: () => void) {
  onSessionLost = handler;
}

/**
 * Single-flight refresh: if several requests hit 401 at once they share one refresh call. Two parallel
 * refreshes would present the same rotated token twice, which the backend treats as token theft.
 */
export function refreshSession(): Promise<AuthResponse | null> {
  if (!refreshInFlight) {
    refreshInFlight = fetch("/api/v1/auth/refresh", { method: "POST", credentials: "same-origin" })
      .then(async (res) => (res.ok ? ((await res.json()) as AuthResponse) : null))
      .catch(() => null)
      .then((session) => {
        setAccessToken(session?.accessToken ?? null);
        return session;
      })
      .finally(() => {
        refreshInFlight = null;
      });
  }
  return refreshInFlight;
}

async function toError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as Problem;
    return new ApiError({ ...body, status: res.status });
  } catch {
    return new ApiError({ status: res.status, detail: res.statusText || "Request failed" });
  }
}

async function send(path: string, init: RequestInit, retry: boolean): Promise<Response> {
  const headers = new Headers(init.headers);
  if (accessToken && !path.startsWith("/api/v1/auth/")) {
    headers.set("Authorization", `Bearer ${accessToken}`);
  }
  if (init.body && !(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const res = await fetch(path, { ...init, headers, credentials: "same-origin" });
  if (res.status === 401 && retry && !path.startsWith("/api/v1/auth/")) {
    const session = await refreshSession();
    if (session) {
      return send(path, init, false);
    }
    onSessionLost();
  }
  return res;
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await send(path, init, true);
  if (!res.ok) {
    throw await toError(res);
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return (await res.json()) as T;
}

export const json = (body: unknown): RequestInit["body"] => JSON.stringify(body);

/** Downloads an authenticated file (e.g. a .tex export) via a temporary object URL. */
export async function download(path: string, fallbackName: string) {
  const res = await send(path, {}, true);
  if (!res.ok) {
    throw await toError(res);
  }
  const disposition = res.headers.get("Content-Disposition") ?? "";
  const name = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? fallbackName;
  const url = URL.createObjectURL(await res.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  URL.revokeObjectURL(url);
}
