import { NextRequest, NextResponse } from "next/server";
import { BACKEND_URL, TOKEN_COOKIE, cookieOptions } from "@/lib/server";

/**
 * Backend-for-frontend proxy: forwards /api/backend/<path> to the Spring Boot API
 * with the token from the httpOnly cookie. Works for JSON, uploads and file downloads.
 */
async function forward(req: NextRequest, { params }: { params: Promise<{ path: string[] }> }) {
  const { path } = await params;
  if (path.some((p) => p === ".." || p === ".")) {
    return NextResponse.json({ detail: "Bad path" }, { status: 400 });
  }
  const url = `${BACKEND_URL}/api/v1/${path.map(encodeURIComponent).join("/")}${req.nextUrl.search}`;

  const headers = new Headers();
  const token = req.cookies.get(TOKEN_COOKIE)?.value;
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const contentType = req.headers.get("content-type");
  if (contentType) headers.set("Content-Type", contentType);
  headers.set("Accept", req.headers.get("accept") ?? "application/json");

  const hasBody = !["GET", "HEAD"].includes(req.method);
  let upstream: Response;
  try {
    upstream = await fetch(url, {
      method: req.method,
      headers,
      body: hasBody ? await req.arrayBuffer() : undefined,
      cache: "no-store",
      redirect: "manual",
    });
  } catch {
    return NextResponse.json(
      { code: "BACKEND_UNAVAILABLE", detail: "The server is not reachable. Please try again shortly." },
      { status: 503 },
    );
  }

  const out = new Headers();
  for (const h of ["content-type", "content-disposition", "content-length", "cache-control"]) {
    const v = upstream.headers.get(h);
    if (v) out.set(h, v);
  }
  const body = upstream.status === 204 ? null : await upstream.arrayBuffer();
  const res = new NextResponse(body, { status: upstream.status, headers: out });
  // An expired or revoked token clears the cookie so the user is sent to sign in.
  if (upstream.status === 401 && token) res.cookies.set(TOKEN_COOKIE, "", cookieOptions(0));
  return res;
}

export { forward as GET, forward as POST, forward as PUT, forward as PATCH, forward as DELETE };
