import type { ServiceType } from '@/api/types';

/** Parte (0 a 1) de um total, protegida contra divisão por zero. */
export function share(part: number, total: number): number {
  return total > 0 ? Math.min(1, Math.max(0, part / total)) : 0;
}

/** Média com vírgula ("4,7") ou "–" sem avaliações. */
export function ratingLabel(average: number | null): string {
  return average === null ? '–' : average.toFixed(1).replace('.', ',');
}

/** Valor compacto para cartões pequenos: R$ 1,2 mil, R$ 3,4 mi. */
export function compactCurrency(amountCents: number): string {
  const reais = amountCents / 100;
  const fmt = (v: number) => v.toLocaleString('pt-BR', { maximumFractionDigits: 1 });
  if (Math.abs(reais) >= 1_000_000) return `R$ ${fmt(reais / 1_000_000)} mi`;
  if (Math.abs(reais) >= 1_000) return `R$ ${fmt(reais / 1_000)} mil`;
  return `R$ ${fmt(reais)}`;
}

/** Ícone (Ionicons) de cada tipo de serviço, usado nos atalhos e cartões de projeto. */
export const SERVICE_ICON: Record<ServiceType, 'videocam' | 'globe-outline' | 'phone-portrait-outline' | 'megaphone-outline' | 'chatbubbles-outline' | 'cube-outline'> = {
  VIDEO: 'videocam',
  WEBSITE: 'globe-outline',
  APP: 'phone-portrait-outline',
  MARKETING: 'megaphone-outline',
  AI_CHATBOT: 'chatbubbles-outline',
  OTHER: 'cube-outline',
};

/** Par de cores do degradê de cada tipo de serviço (no escuro o degradê começa no preto). */
export const SERVICE_COLORS: Record<ServiceType, [string, string]> = {
  VIDEO: ['#3B4BF5', '#8B5CF6'],
  WEBSITE: ['#2A37C2', '#0EA5E9'],
  APP: ['#3B4BF5', '#06B6D4'],
  MARKETING: ['#4C3BF5', '#EC4899'],
  AI_CHATBOT: ['#1E2799', '#14B8A6'],
  OTHER: ['#2A37C2', '#6C7BFF'],
};

export function serviceGradient(type: ServiceType, scheme: 'light' | 'dark'): string {
  const [a, b] = SERVICE_COLORS[type];
  return scheme === 'dark'
    ? `linear-gradient(135deg, #0B0D14 0%, ${a} 65%, ${b} 100%)`
    : `linear-gradient(135deg, ${a} 0%, ${b} 100%)`;
}
