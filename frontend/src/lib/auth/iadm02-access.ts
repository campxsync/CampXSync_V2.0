/**
 * IADM-02 BFF gates. Java remains authoritative for ceilings and auditor deny message.
 * Auditor may attempt mutations so the service can return "Auditor access is read-only".
 */
export function canReadIadm02Config(role: string | null | undefined): boolean {
  return role === 'platform_admin' || role === 'auditor';
}

export function canAttemptIadm02Mutation(role: string | null | undefined): boolean {
  return role === 'platform_admin' || role === 'auditor';
}

/** College-setting delegation desks (US-039…042): R01 platform + R03 institution; R28 view. */
export function canReadIadm02Delegations(role: string | null | undefined): boolean {
  return (
    role === 'platform_admin' ||
    role === 'institution_admin' ||
    role === 'auditor'
  );
}

/** Grant / revoke / renew — R01 and R03 only; Java enforces institute scope. */
export function canMutateIadm02Delegations(role: string | null | undefined): boolean {
  return role === 'platform_admin' || role === 'institution_admin';
}
