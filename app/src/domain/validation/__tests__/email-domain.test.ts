import { isAllowedEmailDomain, isSubdomainEmail } from '../email-domain';

describe('isAllowedEmailDomain', () => {
  const domain = 'campus.example.edu.br';

  it('accepts an e-mail whose domain matches exactly', () => {
    expect(isAllowedEmailDomain('teacher@campus.example.edu.br', domain)).toBe(true);
  });

  it('normalizes case and surrounding spaces', () => {
    expect(isAllowedEmailDomain('  Teacher@CAMPUS.Example.edu.br ', domain)).toBe(true);
    expect(isAllowedEmailDomain('teacher@campus.example.edu.br', 'CAMPUS.example.edu.br')).toBe(
      true,
    );
  });

  it('rejects subdomains such as the student domain', () => {
    expect(isAllowedEmailDomain('student@aluno.campus.example.edu.br', domain)).toBe(false);
  });

  it('rejects look-alike domains that only end with the allowed one', () => {
    expect(isAllowedEmailDomain('x@evilcampus.example.edu.br', domain)).toBe(false);
  });

  it('uses the part after the last @', () => {
    expect(isAllowedEmailDomain('a@campus.example.edu.br@evil.com', domain)).toBe(false);
    expect(isAllowedEmailDomain('"a@b"@campus.example.edu.br', domain)).toBe(true);
  });

  it('rejects malformed input and an empty configured domain', () => {
    expect(isAllowedEmailDomain('no-at-sign', domain)).toBe(false);
    expect(isAllowedEmailDomain('@campus.example.edu.br', domain)).toBe(false);
    expect(isAllowedEmailDomain('teacher@campus.example.edu.br', '')).toBe(false);
  });
});

describe('isSubdomainEmail', () => {
  const domain = 'school.example';

  it('is true for an e-mail on a subdomain of the allowed domain, such as the student one', () => {
    expect(isSubdomainEmail('student@students.school.example', domain)).toBe(true);
    expect(isSubdomainEmail('a@x.y.school.example', domain)).toBe(true);
  });

  it('is false for the allowed domain itself and for unrelated domains', () => {
    expect(isSubdomainEmail('teacher@school.example', domain)).toBe(false);
    expect(isSubdomainEmail('someone@gmail.com', domain)).toBe(false);
    expect(isSubdomainEmail('x@evilschool.example', domain)).toBe(false);
  });

  it('normalizes case and rejects malformed input', () => {
    expect(isSubdomainEmail(' A@Students.SCHOOL.example ', domain)).toBe(true);
    expect(isSubdomainEmail('no-at-sign', domain)).toBe(false);
    expect(isSubdomainEmail('a@students.school.example', '')).toBe(false);
  });
});
