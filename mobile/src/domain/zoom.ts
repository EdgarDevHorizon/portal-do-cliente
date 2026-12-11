/** Níveis de zoom do visualizador de imagem (1 = imagem inteira na largura da tela). */
export const ZOOM_LEVELS: readonly number[] = [1, 1.5, 2, 3, 4];
export const MIN_ZOOM = 1;
export const MAX_ZOOM = 4;

export function zoomIn(current: number): number {
  return ZOOM_LEVELS.find((z) => z > current + 1e-9) ?? MAX_ZOOM;
}

export function zoomOut(current: number): number {
  return [...ZOOM_LEVELS].reverse().find((z) => z < current - 1e-9) ?? MIN_ZOOM;
}

/**
 * Deslocamento de rolagem que mantém o ponto normalizado (0 a 1) no centro da janela
 * depois do zoom. Usado para levar a imagem até o pin selecionado.
 */
export function scrollToCenter(
  point: { x: number; y: number },
  content: { width: number; height: number },
  viewport: { width: number; height: number },
): { x: number; y: number } {
  const clamp = (v: number, max: number) => Math.min(Math.max(v, 0), Math.max(0, max));
  return {
    x: clamp(point.x * content.width - viewport.width / 2, content.width - viewport.width),
    y: clamp(point.y * content.height - viewport.height / 2, content.height - viewport.height),
  };
}
