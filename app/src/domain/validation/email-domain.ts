function domainOf(email: string): string | null {
  const normalizedEmail = email.trim().toLowerCase();
  const at = normalizedEmail.lastIndexOf('@');
  if (at <= 0 || at === normalizedEmail.length - 1) {
    return null;
  }
  return normalizedEmail.slice(at + 1);
}

function normalize(domain: string): string {
  return domain.trim().toLowerCase();
}

export function isAllowedEmailDomain(email: string, allowedDomain: string): boolean {
  const allowed = normalize(allowedDomain);
  return allowed !== '' && domainOf(email) === allowed;
}

export function isSubdomainEmail(email: string, allowedDomain: string): boolean {
  const allowed = normalize(allowedDomain);
  const domain = domainOf(email);
  return allowed !== '' && domain !== null && domain.endsWith(`.${allowed}`);
}
