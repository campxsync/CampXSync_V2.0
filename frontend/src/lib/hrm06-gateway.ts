import { NextRequest, NextResponse } from 'next/server';

const GATEWAY_BASE = process.env.CAMPX_GATEWAY_URL || 'http://localhost:8080';

/**
 * Proxies HRM-06 BFF requests strictly through API Gateway (:8080 -> :8120).
 * Zero @/lib/db imports (UI Independence V1.1).
 */
export async function proxyHrm06ToGateway(
  request: NextRequest,
  subPath: string
): Promise<NextResponse> {
  const qs = request.nextUrl.search || '';
  const targetUrl = `${GATEWAY_BASE}/api/v1/hrm/06/${subPath.replace(/^\/+/, '')}${qs}`;

  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  const forwardKeys = [
    'authorization',
    'content-type',
    'idempotency-key',
    'x-correlation-id',
    'x-tenant-slug',
    'x-tenant-id',
    'x-user-id',
    'x-user-role',
    'x-college-id',
    'x-department-id',
    'x-interview-round-id',
  ];
  for (const key of forwardKeys) {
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
        type: 'https://campxsync.edu/errors/hrm06_gateway_unavailable',
        title: 'Service Unavailable',
        status: 503,
        code: 'HRM06_GATEWAY_UNAVAILABLE',
        detail: 'API Gateway or HRM-06 service (:8120) is unavailable.',
      },
      { status: 503 }
    );
  }
}
