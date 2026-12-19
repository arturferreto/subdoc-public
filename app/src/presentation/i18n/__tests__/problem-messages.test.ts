import { messageForCode, problemMessage } from '../problem-messages';

describe('messageForCode', () => {
  it('maps a known code to its pt-BR message', () => {
    expect(messageForCode('LAST_ADMIN')).toBe('É preciso ter pelo menos um administrador ativo.');
  });

  it('falls back to a generic message for unknown or missing codes', () => {
    expect(messageForCode('SOMETHING_NEW')).toBe('Não foi possível concluir. Tente de novo.');
    expect(messageForCode(null)).toBe('Não foi possível concluir. Tente de novo.');
  });

  it('has a non-empty message for every contract code', () => {
    for (const message of Object.values(problemMessage)) {
      expect(message.trim().length).toBeGreaterThan(0);
    }
  });
});
