import { NextRequest, NextResponse } from 'next/server';
import { createServerClient } from '@supabase/ssr';
import { isTestSessionAllowed } from '@/lib/auth/test-session-gate';
import { loadAuditPersonaCredentials, AuditPersona } from '@/lib/auth/audit-credentials';
import { invalidateRoleCache } from '@/lib/auth/resolve-role';
import { createClient } from '@/lib/supabase/server';

function buildLegacySession(role: string, authUserId?: string, email?: string) {
  if (role === 'college_admin') {
    return {
      id: authUserId || '70a8ffae-b5ad-4c61-a401-16f220893df4',
      email: email || 'campxsync@gmail.com',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        role: 'COLLEGE_ADMIN',
      },
      user_metadata: {
        full_name: 'CampX Dev College Administrator',
      },
    };
  }
  if (role === 'registrar') {
    return {
      id: authUserId || 'c31a0000-0000-4000-8000-000000000031',
      email: email || 'registrar.pilot.campx@gmail.com',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: 'a0000000-0000-0000-0000-000000000002',
        role: 'REGISTRAR',
      },
      user_metadata: {
        full_name: 'CampX Registrar Pilot (R31)',
      },
    };
  }
  if (role === 'institution_admin') {
    return {
      id: authUserId || '7351a4ca-c933-472c-92be-812af62980bc',
      email: email || 'inistituteadmin.campx@gmail.com',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        role: 'INSTITUTION_ADMIN',
      },
      user_metadata: {
        full_name: 'Institution Admin (R03)',
      },
    };
  }
  if (role === 'principal') {
    return {
      id: authUserId || 'c05a0000-0000-4000-8000-000000000005',
      email: email || 'principal.campx@gmail.com',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: 'a0000000-0000-0000-0000-000000000002',
        role: 'PRINCIPAL',
      },
      user_metadata: {
        full_name: 'Dr. Dev Principal (R05)',
      },
    };
  }
  if (role === 'dean') {
    return {
      id: authUserId || 'd07a0000-0000-4000-8000-000000000007',
      email: email || 'dean@campx-demo.test',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: 'a0000000-0000-0000-0000-000000000002',
        role: 'DEAN',
      },
      user_metadata: {
        full_name: 'Dev Dean (R07)',
      },
    };
  }
  if (role === 'hod') {
    return {
      id: authUserId || 'c08a0000-0000-4000-8000-000000000008',
      email: email || 'hod.campx@gmail.com',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: 'a0000000-0000-0000-0000-000000000002',
        role: 'HOD',
      },
      user_metadata: {
        full_name: 'Dev Head of Department (R08)',
      },
    };
  }
  if (role === 'coordinator') {
    return {
      id: authUserId || 'd09a0000-0000-4000-8000-000000000009',
      email: email || 'program.coordinator@campx-demo.test',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        college_id: 'a0000000-0000-0000-0000-000000000002',
        role: 'PROGRAM_COORDINATOR',
      },
      user_metadata: {
        full_name: 'Dev Program Coordinator (R09)',
      },
    };
  }
  if (role === 'faculty') {
    return {
      id: authUserId || '11111111-9e05-0000-0000-000000000001',
      email: email || 'faculty.a1@demo.campxsync.test',
      app_metadata: {
        tenant_id: 'a0000000-0000-0000-0000-000000000001',
        role: 'FACULTY',
      },
      user_metadata: {
        full_name: 'Dr. Rajesh Sharma (Faculty Advisor)',
      },
    };
  }
  if (role === 'platform_admin') {
    return {
      id: authUserId || '54e8308c-ada3-4065-a9fe-51814af6b971',
      email: email || 'platformadmin.campx@gmail.com',
      app_metadata: {
        role: 'SUPER_ADMIN',
      },
      user_metadata: {
        full_name: 'Platform Operator',
      },
    };
  }
  return {
    id: authUserId || '81dd67d3-1d5f-4d8e-8061-a6764861f924',
    email: email || 'student1.campx@gmail.com',
    app_metadata: {
      tenant_id: 'a0000000-0000-0000-0000-000000000001',
      role: 'STUDENT',
    },
    user_metadata: {
      full_name: 'CampX Student 1',
    },
  };
}

async function establishJwtSession(
  req: NextRequest,
  res: NextResponse,
  persona: AuditPersona
): Promise<{ ok: true; userId: string; email: string } | { ok: false; error: string }> {
  const creds = loadAuditPersonaCredentials(persona);
  if (!creds) {
    return { ok: false, error: `Missing audit credentials for persona ${persona}` };
  }

  const url = process.env.NEXT_PUBLIC_SUPABASE_URL;
  const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
  if (!url || !anonKey || anonKey === 'placeholder_anon_key') {
    return { ok: false, error: 'Supabase URL/anon key not configured for JWT-backed test-session' };
  }

  const supabase = createServerClient(url, anonKey, {
    cookies: {
      getAll() {
        return req.cookies.getAll();
      },
      setAll(cookiesToSet: Array<{ name: string; value: string; options?: any }>) {
        cookiesToSet.forEach(({ name, value, options }) => {
          res.cookies.set(name, value, options);
        });
      },
    },
  });

  const { data, error } = await supabase.auth.signInWithPassword({
    email: creds.email,
    password: creds.password,
  });

  if (error || !data.session?.access_token || !data.user?.id) {
    return { ok: false, error: `Supabase sign-in failed for persona ${persona}` };
  }

  return { ok: true, userId: data.user.id, email: data.user.email || creds.email };
}

export async function POST(req: NextRequest) {
  try {
    if (!isTestSessionAllowed()) {
      return NextResponse.json(
        { error: 'Trial test session endpoint is disabled in production.' },
        { status: 403 }
      );
    }

    const { role } = await req.json();
    const persona = (role === 'platform_admin' ||
    role === 'college_admin' ||
    role === 'institution_admin' ||
    role === 'registrar' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'faculty' ||
    role === 'student'
      ? role
      : null) as AuditPersona | null;
    if (!persona) {
      return NextResponse.json({ error: 'Invalid role requested' }, { status: 400 });
    }

    const redirectTo =
      persona === 'platform_admin'
        ? '/platform'
        : persona === 'institution_admin' || persona === 'principal'
          ? '/college/profile'
        : persona === 'dean'
          ? '/college/attendance'
        : persona === 'hod'
          ? '/college/batches'
        : persona === 'coordinator'
          ? '/college/batches'
        : persona === 'faculty'
          ? '/faculty/advisees'
          : persona === 'student'
            ? '/student'
            : persona === 'registrar'
              ? '/college/lifecycle'
              : '/college';

    const res = NextResponse.json({ success: true, redirectTo });
    const jwt = await establishJwtSession(req, res, persona);
    if (!jwt.ok) {
      return NextResponse.json({ error: jwt.error }, { status: 503 });
    }

    const userSession = buildLegacySession(persona, jwt.userId, jwt.email);
    res.cookies.set('campx_test_session', JSON.stringify(userSession), {
      path: '/',
      httpOnly: true,
      sameSite: 'lax',
      secure: process.env.NODE_ENV === 'production',
      maxAge: 86400,
    });
    return NextResponse.json({ success: true, redirectTo, session: userSession }, { headers: res.headers });
  } catch (err: any) {
    return NextResponse.json({ error: err.message }, { status: 500 });
  }
}

export async function GET(req: NextRequest) {
  try {
    if (!isTestSessionAllowed()) {
      return NextResponse.json(
        { error: 'Trial test session endpoint is disabled in production.' },
        { status: 403 }
      );
    }

    const role = req.nextUrl.searchParams.get('role') || 'college_admin';
    const returnTo =
      req.nextUrl.searchParams.get('returnTo') ||
      (role === 'registrar' ? '/college/lifecycle' : '/college/documents');
    const persona = (role === 'platform_admin' ||
    role === 'college_admin' ||
    role === 'institution_admin' ||
    role === 'registrar' ||
    role === 'principal' ||
    role === 'dean' ||
    role === 'hod' ||
    role === 'coordinator' ||
    role === 'faculty' ||
    role === 'student'
      ? role
      : null) as AuditPersona | null;
    if (!persona) {
      return NextResponse.json({ error: 'Invalid role requested' }, { status: 400 });
    }

    const res = NextResponse.redirect(new URL(returnTo, req.url));
    const jwt = await establishJwtSession(req, res, persona);
    if (!jwt.ok) {
      return NextResponse.json(
        {
          error: jwt.error,
          hint: 'H-3 requires real Supabase JWT for personas. Ensure .env.audit credentials and NEXT_PUBLIC_SUPABASE_* are available to Next.js.',
        },
        { status: 503 }
      );
    }

    if (jwt.userId) {
      invalidateRoleCache(jwt.userId);
    }

    const userSession = buildLegacySession(persona, jwt.userId, jwt.email);
    res.cookies.set('campx_test_session', JSON.stringify(userSession), {
      path: '/',
      httpOnly: true,
      sameSite: 'lax',
      secure: process.env.NODE_ENV === 'production',
      maxAge: 86400,
    });
    return res;
  } catch (err: any) {
    return NextResponse.json({ error: err.message }, { status: 500 });
  }
}

export async function DELETE(req: NextRequest) {
  try {
    const rawCookie = req.cookies.get('campx_test_session')?.value;
    if (rawCookie) {
      const parsed = JSON.parse(rawCookie) as { id?: string };
      if (parsed?.id) invalidateRoleCache(parsed.id);
    }
  } catch {
    // ignore invalid test-session cookie during logout
  }
  try {
    const supabase = await createClient();
    const { data } = await supabase.auth.getUser();
    if (data?.user?.id) {
      invalidateRoleCache(data.user.id);
    }
  } catch {
    // ignore if session already cleared
  }
  const res = NextResponse.json({ success: true });
  res.cookies.delete('campx_test_session');
  return res;
}
