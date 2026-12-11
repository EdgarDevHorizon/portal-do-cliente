const currency = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });

export function formatCurrency(amountCents: number): string {
  return currency.format(amountCents / 100);
}

/** Data ISO (AAAA-MM-DD ou data e hora) para DD/MM/AAAA, sem depender do fuso do aparelho. */
export function formatDate(iso: string | null | undefined): string {
  if (!iso) {
    return 'Sem data';
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
  if (!match) {
    return iso;
  }
  return `${match[3]}/${match[2]}/${match[1]}`;
}

/** Dias até a data (negativo se já passou), comparando só o dia do calendário. */
export function daysUntil(isoDate: string, today: Date = new Date()): number {
  const [y, m, d] = isoDate.slice(0, 10).split('-').map(Number);
  const target = Date.UTC(y ?? 0, (m ?? 1) - 1, d ?? 1);
  const base = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate());
  return Math.round((target - base) / 86_400_000);
}

export function dueLabel(isoDate: string | null | undefined, today: Date = new Date()): string {
  if (!isoDate) {
    return 'Sem prazo';
  }
  const days = daysUntil(isoDate, today);
  if (days === 0) return 'Vence hoje';
  if (days === 1) return 'Vence amanhã';
  if (days > 1) return `Faltam ${days} dias`;
  if (days === -1) return 'Venceu ontem';
  return `Atrasado ${-days} dias`;
}

export function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const first = parts[0]?.[0] ?? '';
  const last = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? '') : '';
  return (first + last).toUpperCase();
}
