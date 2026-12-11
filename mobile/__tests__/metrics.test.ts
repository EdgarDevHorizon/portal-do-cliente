import { compactCurrency, ratingLabel, share } from '@/domain/metrics';

describe('regras do painel do admin', () => {
  it('calcula a parte de um total sem dividir por zero', () => {
    expect(share(1, 0)).toBe(0);
    expect(share(3, 4)).toBe(0.75);
  });

  it('formata nota e valores compactos', () => {
    expect(ratingLabel(4.66)).toBe('4,7');
    expect(ratingLabel(null)).toBe('–');
    expect(compactCurrency(1_250_000)).toBe('R$ 12,5 mil');
    expect(compactCurrency(250_000_000)).toBe('R$ 2,5 mi');
    expect(compactCurrency(9_900)).toBe('R$ 99');
  });
});
