import { NextRequest, NextResponse } from 'next/server';
import { proxyHrm08ToGateway } from '@/lib/hrm08-gateway';

export async function GET(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  const joined = (path || []).join('/');
  if (joined !== '' && joined !== 'summary' && joined !== 'my/summary') {
    return NextResponse.json(
      {
        type: 'https://campxsync.dev/problems/hrm08/hrm08_invalid_path',
        title: 'Forbidden',
        status: 403,
        code: 'HRM08_MY_ANALYTICS_PATH_DENIED',
        detail: 'Only /my/summary is permitted on the self-service analytics BFF.',
      },
      { status: 403, headers: { 'X-Content-Type-Options': 'nosniff' } }
    );
  }
  return proxyHrm08ToGateway(request, 'my/summary');
}
