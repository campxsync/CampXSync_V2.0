import fs from 'fs';
import path from 'path';

export type AuditPersona =
  | 'platform_admin'
  | 'college_admin'
  | 'institution_admin'
  | 'registrar'
  | 'principal'
  | 'dean'
  | 'hod'
  | 'coordinator'
  | 'faculty'
  | 'student';

const PERSONA_ENV: Record<AuditPersona, { emailKey: string; passwordKey: string }> = {
  platform_admin: { emailKey: 'PLATFORM_ADMIN_EMAIL', passwordKey: 'PLATFORM_ADMIN_PW' },
  college_admin: { emailKey: 'COLLEGE_ADMIN_EMAIL', passwordKey: 'COLLEGE_ADMIN_PW' },
  institution_admin: { emailKey: 'INSTITUTION_ADMIN_EMAIL', passwordKey: 'INSTITUTION_ADMIN_PW' },
  registrar: { emailKey: 'REGISTRAR_PILOT_EMAIL', passwordKey: 'REGISTRAR_PILOT_PW' },
  principal: { emailKey: 'PRINCIPAL_EMAIL', passwordKey: 'PRINCIPAL_PW' },
  dean: { emailKey: 'DEAN_EMAIL', passwordKey: 'DEAN_PW' },
  /** Populated only after D-02/D-04 R08 synthetic seed — Wave C readiness wires the key names. */
  hod: { emailKey: 'HOD_EMAIL', passwordKey: 'HOD_PW' },
  coordinator: { emailKey: 'COORDINATOR_EMAIL', passwordKey: 'COORDINATOR_PW' },
  faculty: { emailKey: 'FACULTY_EMAIL', passwordKey: 'FACULTY_PW' },
  student: { emailKey: 'STUDENT1_EMAIL', passwordKey: 'STUDENT1_PW' },
};

function loadCadmSeedPersona(key: 'r03demo' | 'r05demo'): { email: string; password: string } | null {
  try {
    const seedPath = path.resolve(process.cwd(), '..', 'docs', 'iadm', 'iadm-02', 'evidence', '.local', 'seed_accounts.json');
    const altSeedPath = path.resolve(process.cwd(), 'docs', 'iadm', 'iadm-02', 'evidence', '.local', 'seed_accounts.json');
    const filePath = fs.existsSync(seedPath) ? seedPath : altSeedPath;
    if (!fs.existsSync(filePath)) return null;
    const raw = JSON.parse(fs.readFileSync(filePath, 'utf8'));
    const email = raw?.[key]?.email;
    const password = raw?.[key]?.password;
    if (!email || !password) return null;
    return { email, password };
  } catch {
    return null;
  }
}

/**
 * Loads persona email/password from process.env or repo-root `.env.audit`.
 * Never logs or returns secrets in error messages.
 */
export function loadAuditPersonaCredentials(persona: AuditPersona): { email: string; password: string } | null {
  const keys = PERSONA_ENV[persona];
  let email = process.env[keys.emailKey];
  let password = process.env[keys.passwordKey];

  if (!email || !password) {
    try {
      const auditPath = path.resolve(process.cwd(), '..', '.env.audit');
      const altPath = path.resolve(process.cwd(), '.env.audit');
      const filePath = fs.existsSync(auditPath) ? auditPath : altPath;
      if (fs.existsSync(filePath)) {
        const raw = fs.readFileSync(filePath, 'utf8');
        for (const line of raw.split(/\r?\n/)) {
          const trimmed = line.trim();
          if (!trimmed || trimmed.startsWith('#')) continue;
          const idx = trimmed.indexOf('=');
          if (idx <= 0) continue;
          const k = trimmed.slice(0, idx).trim();
          const v = trimmed.slice(idx + 1).trim();
          if (k === keys.emailKey) email = v;
          if (k === keys.passwordKey) password = v;
        }
      }
    } catch {
      return null;
    }
  }

  if (persona === 'institution_admin' && (!email || !password)) {
    const seeded = loadCadmSeedPersona('r03demo');
    if (seeded) {
      email = seeded.email;
      password = seeded.password;
    }
  }

  if (persona === 'principal' && (!email || !password)) {
    const seeded = loadCadmSeedPersona('r05demo');
    if (seeded) {
      email = seeded.email;
      password = seeded.password;
    }
  }

  if (!email || !password) return null;
  return { email, password };
}
