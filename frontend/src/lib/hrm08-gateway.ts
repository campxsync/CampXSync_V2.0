import { NextRequest, NextResponse } from 'next/server';
import { extractAccessTokenFromCookies } from '@/lib/auth/jwt-verifier';

const GATEWAY_BASE = process.env.CAMPX_GATEWAY_URL || 'http://localhost:8080';
const MAX_BFF_BODY_BYTES = 1024 * 1024; // 1 MB cap

const BLOCKED_INTERNAL_PREFIXES = ['integrations/', 'integrations', 'snapshots/ingest'];

/**
 * Hardened BFF proxy for HRM-08 HR Analytics & Reports Service (:8080 -> :8122).
 * Security invariants (US-032..US-035, US-040):
 *  - ZERO direct database imports (UI Independence V1.1.1).
 *  - Iterative decode + strict path validation rejecting traversal (.., %2e, %2f, \, %5c, ?, #, control chars).
 *  - Blocks internal R27 service-only endpoints (integrations/*, snapshots/ingest) from browser BFF.
 *  - Extracts Supabase JWT from cookies when Authorization header is absent; strips all client-forged
 *    X-User-*, X-Tenant-*, X-College-*, X-Department-*, X-Employee-*, X-Client-Scope, and X-Gateway-* headers.
 */
export async function proxyHrm08ToGateway(
  request: NextRequest,
  subPath: string
): Promise<NextResponse> {
  const raw = subPath || '';
  const decoded = decodeIteratively(raw);
  if (
    raw.includes('..') ||
    decoded.includes('..') ||
    raw.includes('\\') ||
    decoded.includes('\\') ||
    raw.includes('\0') ||
    decoded.includes('\0') ||
    raw.includes('?') ||
    decoded.includes('?') ||
    raw.includes('#') ||
    decoded.includes('#') ||
    /%2e|%2f|%5c|%00|%3f|%23/i.test(raw) ||
    /%2e|%2f|%5c|%00|%3f|%23/i.test(decoded) ||
    /[\s\r\n]/.test(decoded)
  ) {
    return NextResponse.json(
      {
        type: 'https://campxsync.dev/problems/hrm08/hrm08_invalid_path',
        title: 'Bad Request',
        status: 400,
        code: 'HRM08_INVALID_PATH',
        detail: 'Path traversal or query/fragment injection characters are prohibited.',
      },
      { status: 400, headers: { 'X-Content-Type-Options': 'nosniff' } }
    );
  }

  const cleaned = decoded.replace(/^\/+/, '');
  const lower = cleaned.toLowerCase();
  if (BLOCKED_INTERNAL_PREFIXES.some((p) => lower === p || lower.startsWith(p))) {
    return NextResponse.json(
      {
        type: 'https://campxsync.dev/problems/hrm08/hrm08_bff_internal_route_denied',
        title: 'Forbidden',
        status: 403,
        code: 'HRM08_BFF_INTERNAL_ROUTE_DENIED',
        detail: 'Internal service-to-service endpoints are not exposed through the web BFF.',
      },
      { status: 403, headers: { 'X-Content-Type-Options': 'nosniff' } }
    );
  }

  const qs = request.nextUrl.search || '';
  const targetUrl = `${GATEWAY_BASE}/api/v1/hrm/08/${cleaned}${qs}`;

  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  const safeForwardKeys = [
    'authorization',
    'content-type',
    'idempotency-key',
    'if-match',
    'x-correlation-id',
    'x-break-glass-reason',
  ];
  for (const key of safeForwardKeys) {
    const val = request.headers.get(key);
    if (val) headers[key] = val;
  }
  if (!headers['authorization']) {
    const cookieToken = extractAccessTokenFromCookies(request.cookies);
    if (cookieToken) {
      headers['authorization'] = `Bearer ${cookieToken}`;
    }
  }

  let body: string | undefined;
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    body = await request.text();
    if (Buffer.byteLength(body, 'utf8') > MAX_BFF_BODY_BYTES) {
      return NextResponse.json(
        {
          type: 'https://campxsync.dev/problems/hrm08/hrm08_payload_too_large',
          title: 'Payload Too Large',
          status: 413,
          code: 'HRM08_PAYLOAD_TOO_LARGE',
          detail: 'Request payload exceeds 1 MB BFF limit.',
        },
        { status: 413, headers: { 'X-Content-Type-Options': 'nosniff' } }
      );
    }
  }

  try {
    const res = await fetch(targetUrl, {
      method: request.method,
      headers,
      body,
      cache: 'no-store',
      signal: AbortSignal.timeout(15000),
    });
    const text = await res.text();
    const ct = res.headers.get('content-type') || '';
    const safeCt = ct.includes('application/problem+json')
      ? 'application/problem+json; charset=utf-8'
      : 'application/json; charset=utf-8';
    return new NextResponse(text, {
      status: res.status,
      headers: {
        'Content-Type': safeCt,
        'X-Content-Type-Options': 'nosniff',
      },
    });
  } catch {
    return NextResponse.json(
      {
        type: 'https://campxsync.dev/problems/hrm08/hrm08_gateway_unavailable',
        title: 'Service Unavailable',
        status: 503,
        code: 'HRM08_GATEWAY_UNAVAILABLE',
        detail: 'API Gateway or HRM-08 HR Analytics service (:8122) is unavailable.',
      },
      { status: 503, headers: { 'X-Content-Type-Options': 'nosniff' } }
    );
  }
}

function decodeIteratively(input: string): string {
  let cur = input;
  for (let i = 0; i < 3; i++) {
    try {
      const next = decodeURIComponent(cur);
      if (next === cur) break;
      cur = next;
    } catch {
      break;
    }
  }
  return cur;
}
