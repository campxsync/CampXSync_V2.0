import { NextRequest, NextResponse } from 'next/server';

const GATEWAY_BASE = process.env.CAMPX_GATEWAY_URL || 'http://localhost:8080';

/**
 * Proxies HRM-07 Exit Management BFF requests strictly through API Gateway (:8080 -> :8121).
 * Security controls (US-040 / Zero Trust Client Identity):
 * - Zero @/lib/db imports (UI Independence V1.1.1).
 * - Rejects path traversal (.., %2e, %2f, \, null bytes) with 400.
 * - Strips all client-forged X-User-*, X-Tenant-*, X-College-*, X-Department-*,
 *   X-Employee-*, and X-Gateway-* headers; identity derives exclusively from verified JWT at Gateway.
 */
export async function proxyHrm07ToGateway(
  request: NextRequest,
  subPath: string
): Promise<NextResponse> {
  const raw = subPath || '';
  const decoded = decodeSafely(raw);
  if (
    raw.includes('..') ||
    decoded.includes('..') ||
    raw.includes('\\') ||
    decoded.includes('\\') ||
    raw.includes('\0') ||
    decoded.includes('\0') ||
    /%2e/i.test(raw) ||
    /%5c/i.test(raw)
  ) {
    return NextResponse.json(
      {
        type: 'https://campxsync.edu/errors/hrm07_invalid_path',
        title: 'Bad Request',
        status: 400,
        code: 'HRM07_INVALID_PATH',
        detail: 'Path traversal characters are prohibited.',
      },
      { status: 400 }
    );
  }

  const qs = request.nextUrl.search || '';
  const cleaned = raw.replace(/^\/+/, '');
  const targetUrl = `${GATEWAY_BASE}/api/v1/hrm/07/${cleaned}${qs}`;

  // Zero Trust: forward ONLY bearer auth, content metadata, concurrency, and correlation headers.
  // Never forward client-supplied X-User-*, X-Tenant-*, X-College-*, X-Department-*, or X-Gateway-*.
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  const safeForwardKeys = [
    'authorization',
    'content-type',
    'idempotency-key',
    'if-match',
    'x-correlation-id',
  ];
  for (const key of safeForwardKeys) {
    const val = request.headers.get(key);
    if (val) headers[key] = val;
  }

  let body: string | undefined;
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    body = await request.text();
  }

  try {
    const res = await fetch(targetUrl, {
      method: request.method,
      headers,
      body,
      cache: 'no-store',
    });
    const text = await res.text();
    return new NextResponse(text, {
      status: res.status,
      headers: {
        'Content-Type': res.headers.get('content-type') || 'application/json; charset=utf-8',
      },
    });
  } catch {
    return NextResponse.json(
      {
        type: 'https://campxsync.edu/errors/hrm07_gateway_unavailable',
        title: 'Service Unavailable',
        status: 503,
        code: 'HRM07_GATEWAY_UNAVAILABLE',
        detail: 'API Gateway or HRM-07 Exit Management service (:8121) is unavailable.',
      },
      { status: 503 }
    );
  }
}

function decodeSafely(input: string): string {
  try {
    return decodeURIComponent(input);
  } catch {
    return input;
  }
}
