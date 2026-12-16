import "server-only";

/** Where the Next.js server reaches the Spring Boot API. */
export const BACKEND_URL = (process.env.BACKEND_URL ?? "http://localhost:8080").replace(/\/$/, "");

/** The httpOnly cookie that holds the API token. JavaScript in the browser never sees it. */
export const TOKEN_COOKIE = "re_token";

export function cookieOptions(maxAgeSeconds: number) {
  return {
    httpOnly: true,
    sameSite: "lax" as const,
    secure: process.env.NODE_ENV === "production" && process.env.INSECURE_COOKIES !== "true",
    path: "/",
    maxAge: maxAgeSeconds,
  };
}
