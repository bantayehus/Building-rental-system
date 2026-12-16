import { NextRequest, NextResponse } from "next/server";
import { BACKEND_URL, TOKEN_COOKIE, cookieOptions } from "@/lib/server";

/**
 * Login, registration and logout. The token from the API is stored in an httpOnly
 * cookie; the browser only receives the user profile.
 */
export async function POST(req: NextRequest, { params }: { params: Promise<{ action: string }> }) {
  const { action } = await params;

  if (action === "logout") {
    const res = NextResponse.json({ ok: true });
    res.cookies.set(TOKEN_COOKIE, "", cookieOptions(0));
    return res;
  }
  if (action !== "login" && action !== "register") {
    return NextResponse.json({ detail: "Not found" }, { status: 404 });
  }

  let upstream: Response;
  try {
    upstream = await fetch(`${BACKEND_URL}/api/v1/auth/${action}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: await req.text(),
      cache: "no-store",
    });
  } catch {
    return NextResponse.json(
      { code: "BACKEND_UNAVAILABLE", detail: "The server is not reachable. Please try again shortly." },
      { status: 503 },
    );
  }
  const data = await upstream.json().catch(() => ({}));
  if (!upstream.ok) return NextResponse.json(data, { status: upstream.status });

  const res = NextResponse.json({ me: data.me });
  res.cookies.set(TOKEN_COOKIE, data.token, cookieOptions(Number(data.expiresInMinutes ?? 720) * 60));
  return res;
}
