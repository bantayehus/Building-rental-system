/** Errors from the API, with the backend's stable code and any field errors. */
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public fieldErrors: Record<string, string> = {},
  ) {
    super(message);
  }
}

type Query = Record<string, string | number | boolean | undefined | null>;

export function withQuery(path: string, query?: Query) {
  if (!query) return path;
  const qs = new URLSearchParams();
  Object.entries(query).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") qs.set(k, String(v));
  });
  const s = qs.toString();
  return s ? `${path}${path.includes("?") ? "&" : "?"}${s}` : path;
}

/** Calls the Spring Boot API through the Next.js proxy (the token lives in an httpOnly cookie). */
export async function api<T = unknown>(path: string, init: RequestInit & { query?: Query } = {}): Promise<T> {
  const { query, ...rest } = init;
  const isForm = typeof FormData !== "undefined" && rest.body instanceof FormData;
  const res = await fetch(withQuery(`/api/backend${path}`, query), {
    ...rest,
    headers: isForm ? rest.headers : { "Content-Type": "application/json", ...(rest.headers ?? {}) },
    cache: "no-store",
  });
  if (res.status === 204) return undefined as T;
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    const err = new ApiError(res.status, data.code ?? "ERROR", data.detail ?? "Something went wrong", data.errors ?? {});
    if (typeof window !== "undefined") {
      // An expired session sends the user to sign in again; checking "/me" on a public page must not.
      const publicPage = ["/", "/login", "/register"].includes(window.location.pathname);
      if (res.status === 401 && path !== "/me" && !publicPage) window.location.href = "/login";
      if (res.status === 402) window.dispatchEvent(new CustomEvent("subscription-inactive"));
    }
    throw err;
  }
  return data as T;
}

export const apiGet = <T,>(path: string, query?: Query) => api<T>(path, { query });
export const apiPost = <T,>(path: string, body?: unknown) =>
  api<T>(path, { method: "POST", body: body === undefined ? undefined : JSON.stringify(body) });
export const apiPut = <T,>(path: string, body: unknown) => api<T>(path, { method: "PUT", body: JSON.stringify(body) });
export const apiPatch = <T,>(path: string, body: unknown) => api<T>(path, { method: "PATCH", body: JSON.stringify(body) });
export const apiDelete = (path: string) => api<void>(path, { method: "DELETE" });

export function fileUrl(id: string) {
  return `/api/backend/files/${id}`;
}

export async function authCall(action: "login" | "register" | "logout", body?: unknown) {
  const res = await fetch(`/api/auth/${action}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new ApiError(res.status, data.code ?? "ERROR", data.detail ?? "Something went wrong", data.errors ?? {});
  return data;
}

/** Uploads a receipt or logo and returns the stored file's id. */
export async function uploadFile(file: File) {
  const form = new FormData();
  form.append("file", file);
  return api<{ id: string; name: string }>("/files", { method: "POST", body: form });
}
