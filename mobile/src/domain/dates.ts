/**
 * Datas "puras" (LocalDate do backend, AAAA-MM-DD) convertidas no fuso do aparelho,
 * sem passar por UTC: o dia escolhido no calendário é o dia que vai para a API.
 */
export function isoFromLocalDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/** "2026-12-31" → Date ao meio-dia local (evita virar o dia em fusos com horário de verão). */
export function localDateFromIso(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y!, (m ?? 1) - 1, d ?? 1, 12);
}

/** Hoje no fuso do aparelho, como AAAA-MM-DD. */
export function todayIsoLocal(now: Date = new Date()): string {
  return isoFromLocalDate(now);
}

/** Soma dias a uma data AAAA-MM-DD. */
export function addDaysIso(iso: string, days: number): string {
  const date = localDateFromIso(iso);
  date.setDate(date.getDate() + days);
  return isoFromLocalDate(date);
}
