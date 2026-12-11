/**
 * Conversão de pins entre pixels na tela e coordenadas normalizadas (0 a 1) relativas à imagem
 * original. Normalizar faz o pin ficar no mesmo ponto da imagem em qualquer tamanho de tela.
 */

export interface Size {
  width: number;
  height: number;
}

export interface Rect extends Size {
  /** Deslocamento da imagem dentro do contêiner (faixas vazias do modo "contain"). */
  x: number;
  y: number;
}

export interface Point {
  x: number;
  y: number;
}

/** Precisão gravada no banco: numeric(6,5). */
const DECIMALS = 5;

function round(value: number): number {
  const factor = 10 ** DECIMALS;
  return Math.round(value * factor) / factor;
}

function clamp01(value: number): number {
  return Math.min(1, Math.max(0, value));
}

/**
 * Área que a imagem ocupa dentro do contêiner no modo "contain" (inteira, sem cortar,
 * centralizada). É sobre essa área que o pin é calculado.
 */
export function containRect(container: Size, image: Size): Rect {
  if (container.width <= 0 || container.height <= 0 || image.width <= 0 || image.height <= 0) {
    return { x: 0, y: 0, width: 0, height: 0 };
  }
  const scale = Math.min(container.width / image.width, container.height / image.height);
  const width = image.width * scale;
  const height = image.height * scale;
  return { x: (container.width - width) / 2, y: (container.height - height) / 2, width, height };
}

/**
 * Toque em pixels (relativo ao contêiner) para coordenadas normalizadas.
 * Retorna null se o toque caiu fora da imagem (nas faixas vazias).
 */
export function toNormalizedPoint(touch: Point, imageRect: Rect): Point | null {
  if (imageRect.width <= 0 || imageRect.height <= 0) {
    return null;
  }
  const relX = (touch.x - imageRect.x) / imageRect.width;
  const relY = (touch.y - imageRect.y) / imageRect.height;
  // Tolerância de meio pixel para toques exatamente na borda.
  const tolX = 0.5 / imageRect.width;
  const tolY = 0.5 / imageRect.height;
  if (relX < -tolX || relX > 1 + tolX || relY < -tolY || relY > 1 + tolY) {
    return null;
  }
  return { x: round(clamp01(relX)), y: round(clamp01(relY)) };
}

/** Coordenadas normalizadas para pixels (relativos ao contêiner), para desenhar o pin. */
export function fromNormalizedPoint(point: Point, imageRect: Rect): Point {
  return {
    x: imageRect.x + clamp01(point.x) * imageRect.width,
    y: imageRect.y + clamp01(point.y) * imageRect.height,
  };
}

export function isNormalized(point: Point): boolean {
  return point.x >= 0 && point.x <= 1 && point.y >= 0 && point.y <= 1;
}
