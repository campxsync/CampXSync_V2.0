import { NextRequest } from 'next/server';
import { proxyHrm08ToGateway } from '@/lib/hrm08-gateway';

export async function GET(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm08ToGateway(request, (path || []).join('/'));
}

export async function POST(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm08ToGateway(request, (path || []).join('/'));
}

export async function PUT(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm08ToGateway(request, (path || []).join('/'));
}

export async function PATCH(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm08ToGateway(request, (path || []).join('/'));
}

export async function DELETE(request: NextRequest, context: { params: Promise<{ path?: string[] }> }) {
  const { path } = await context.params;
  return proxyHrm08ToGateway(request, (path || []).join('/'));
}
