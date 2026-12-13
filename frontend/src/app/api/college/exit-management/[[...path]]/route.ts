import { NextRequest } from 'next/server';
import { proxyHrm07ToGateway } from '@/lib/hrm07-gateway';

export async function GET(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, (path || []).join('/'));
}

export async function POST(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, (path || []).join('/'));
}

export async function PUT(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, (path || []).join('/'));
}

export async function PATCH(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, (path || []).join('/'));
}

export async function DELETE(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm07ToGateway(request, (path || []).join('/'));
}
