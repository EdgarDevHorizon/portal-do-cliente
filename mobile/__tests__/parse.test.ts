import { parseAmountToCents, parseDateInput } from '@/domain/parse';

describe('valor e data digitados', () => {
  it('converte valores em reais para centavos', () => {
    expect(parseAmountToCents('1.500,00')).toBe(150_000);
    expect(parseAmountToCents('R$ 90')).toBe(9_000);
    expect(parseAmountToCents('1234.5')).toBe(123_450);
    expect(parseAmountToCents('1.500')).toBe(150_000);
    expect(parseAmountToCents('0')).toBeNull();
    expect(parseAmountToCents('abc')).toBeNull();
  });

  it('aceita data no formato brasileiro ou ISO e recusa data inexistente', () => {
    expect(parseDateInput('20/12/2026')).toBe('2026-12-20');
    expect(parseDateInput('2026-12-20')).toBe('2026-12-20');
    expect(parseDateInput('2026-02-30')).toBeNull();
  });
});
