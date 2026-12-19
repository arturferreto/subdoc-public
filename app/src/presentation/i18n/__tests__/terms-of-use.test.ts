import { termsDocument, type TermsSection } from '../terms-of-use';

const textOf = (sections: TermsSection[]) =>
  sections.flatMap((section) => [section.title ?? '', ...section.body.flat()]).join('\n');

describe('termsDocument', () => {
  it('names the institution and the contact the build gives', () => {
    const text = textOf(
      termsDocument({
        institution: 'Escola Exemplo, Unidade Centro',
        contact: 'dados@school.example',
      }),
    );

    expect(text).toContain('a LGPD): Escola Exemplo, Unidade Centro. Essa instituição decide');
    expect(text).toContain('sobre dados: dados@school.example.');
  });

  it('falls back to generic texts when the build has neither', () => {
    const text = textOf(termsDocument({ institution: null, contact: null }));

    expect(text).toContain('a LGPD): a instituição de ensino que oferece o app. Essa instituição');
    expect(text).toContain('sobre dados: a administração do campus.');
  });

  it('shows no placeholder of the draft and no institution name of its own', () => {
    const text = textOf(termsDocument({ institution: null, contact: null }));

    expect(text).not.toContain('[');
    expect(text).not.toContain('Campus');
  });
});
