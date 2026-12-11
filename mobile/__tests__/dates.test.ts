import { addDaysIso, isoFromLocalDate, localDateFromIso, todayIsoLocal } from '@/domain/dates';

describe('datas locais (LocalDate)', () => {
  it('converte sem virar o dia por causa do fuso', () => {
    expect(isoFromLocalDate(new Date(2026, 11, 31, 23, 59))).toBe('2026-12-31');
    expect(isoFromLocalDate(new Date(2026, 0, 1, 0, 1))).toBe('2026-01-01');
    expect(isoFromLocalDate(localDateFromIso('2026-02-28'))).toBe('2026-02-28');
  });

  it('soma dias atravessando meses e anos', () => {
    expect(addDaysIso('2026-12-30', 3)).toBe('2027-01-02');
    expect(addDaysIso('2028-02-28', 1)).toBe('2028-02-29');
    expect(todayIsoLocal(new Date(2026, 11, 9, 8))).toBe('2026-12-09');
  });
});
