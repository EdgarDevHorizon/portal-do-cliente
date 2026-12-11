import type { Me, Version } from '@/api/types';

/**
 * Botão "Baixar arquivo final": só depois da aprovação (docs/decisoes.md, item 6), para quem
 * já enxerga a versão (cliente do projeto ou equipe). O backend confere de novo e audita o download.
 */
export function canDownloadFinal(user: Me | null, version: Pick<Version, 'reviewStatus'> | null | undefined): boolean {
  return !!user && !!version && version.reviewStatus === 'APPROVED';
}
