import { NextRequest, NextResponse } from 'next/server';
import { createClient } from '@/lib/supabase/server';

const GATEWAY_URL = process.env.NEXT_PUBLIC_API_GATEWAY_URL || 'http://127.0.0.1:8080';

async function proxyToHrm05(request: NextRequest, pathSegments: string[]) {
  const supabase = await createClient();
  const { data: { session } } = await supabase.auth.getSession();
  const token = session?.access_token;

  const subPath = pathSegments.join('/');
  const qs = request.nextUrl.search || '';
  const targetUrl = `${GATEWAY_URL}/api/v1/hrm/05/${subPath}${qs}`;

  const headers: Record<string, string> = {
    'Accept': 'application/json',
    'Content-Type': 'application/json',
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  const idem = request.headers.get('Idempotency-Key');
  if (idem) headers['Idempotency-Key'] = idem;
  const ifMatch = request.headers.get('If-Match');
  if (ifMatch) headers['If-Match'] = ifMatch;

  const init: RequestInit = {
    method: request.method,
    headers,
    cache: 'no-store',
  };
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    const bodyText = await request.text();
    if (bodyText) init.body = bodyText;
  }

  try {
    const upstream = await fetch(targetUrl, init);
    const text = await upstream.text();
    const contentType = upstream.headers.get('content-type') || 'application/json';
    return new NextResponse(text, {
      status: upstream.status,
      headers: { 'Content-Type': contentType },
    });
  } catch {
    return NextResponse.json(
      {
        type: 'https://campxsync.edu/errors/hrm05_unavailable',
        title: 'Service Unavailable',
        status: 503,
        code: 'HRM05_GATEWAY_UNAVAILABLE',
        detail: 'HRM-05 Payroll Fixation Service is temporarily unreachable via API Gateway.',
      },
      { status: 503, headers: { 'Content-Type': 'application/problem+json' } }
    );
  }
}

export async function GET(req: NextRequest, ctx: { params: Promise<{ path: string[] }> }) {
  const { path } = await ctx.params;
  return proxyToHrm05(req, path);
}

export async function POST(req: NextRequest, ctx: { params: Promise<{ path: string[] }> }) {
  const { path } = await ctx.params;
  return proxyToHrm05(req, path);
}

export async function PUT(req: NextRequest, ctx: { params: Promise<{ path: string[] }> }) {
  const { path } = await ctx.params;
  return proxyToHrm05(req, path);
}

export async function PATCH(req: NextRequest, ctx: { params: Promise<{ path: string[] }> }) {
  const { path } = await ctx.params;
  return proxyToHrm05(req, path);
}
