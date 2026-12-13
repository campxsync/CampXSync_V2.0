import { NextRequest } from 'next/server';
import { proxyHrm07ToGateway } from '@/lib/hrm07-gateway';

function resolveMyExitSubPath(path?: string[]): string {
  if (!path || path.length === 0) return 'my/exit';
  const joined = path.join('/');
  if (joined === 'notice/preview') return 'notice/preview';
  if (joined.startsWith('cases/')) return joined;
  if (joined.startsWith('clearances')) return joined;
  return `my/${joined}`;
}

export async function GET(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, resolveMyExitSubPath(path));
}

export async function POST(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, resolveMyExitSubPath(path));
}

export async function PATCH(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, resolveMyExitSubPath(path));
}

export async function PUT(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, resolveMyExitSubPath(path));
}
