import { containRect, fromNormalizedPoint, isNormalized, toNormalizedPoint } from '@/domain/pin';

describe('conversão do pin para coordenadas normalizadas', () => {
  const image = { width: 1600, height: 900 };

  it('converte o toque em fração da largura e da altura da imagem', () => {
    const rect = containRect({ width: 400, height: 225 }, image);
    expect(toNormalizedPoint({ x: 100, y: 45 }, rect)).toEqual({ x: 0.25, y: 0.2 });
    expect(toNormalizedPoint({ x: 0, y: 0 }, rect)).toEqual({ x: 0, y: 0 });
    expect(toNormalizedPoint({ x: 400, y: 225 }, rect)).toEqual({ x: 1, y: 1 });
  });

  it('mantém o pin no mesmo ponto da imagem em telas de 375 px e 1920 px', () => {
    const pin = { x: 0.731, y: 0.284 };
    const phone = containRect({ width: 375, height: 375 * (9 / 16) }, image);
    const desktop = containRect({ width: 1920, height: 1080 }, image);

    const onPhone = fromNormalizedPoint(pin, phone);
    const onDesktop = fromNormalizedPoint(pin, desktop);

    // Mesma posição relativa, pixels diferentes.
    expect(onPhone.x / phone.width).toBeCloseTo(onDesktop.x / desktop.width, 10);
    expect(onPhone.y / phone.height).toBeCloseTo(onDesktop.y / desktop.height, 10);
    // E a volta devolve o mesmo valor normalizado nos dois tamanhos.
    expect(toNormalizedPoint(onPhone, phone)).toEqual(pin);
    expect(toNormalizedPoint(onDesktop, desktop)).toEqual(pin);
  });

  it('desconta as faixas vazias quando a imagem não preenche o contêiner (modo contain)', () => {
    // Imagem 16:9 num contêiner quadrado: sobram faixas em cima e embaixo.
    const rect = containRect({ width: 320, height: 320 }, image);
    expect(rect).toEqual({ x: 0, y: 70, width: 320, height: 180 });

    expect(toNormalizedPoint({ x: 160, y: 160 }, rect)).toEqual({ x: 0.5, y: 0.5 });
    expect(fromNormalizedPoint({ x: 0.5, y: 0 }, rect)).toEqual({ x: 160, y: 70 });
  });

  it('ignora toques fora da imagem', () => {
    const rect = containRect({ width: 320, height: 320 }, image);
    expect(toNormalizedPoint({ x: 160, y: 20 }, rect)).toBeNull();
    expect(toNormalizedPoint({ x: 160, y: 300 }, rect)).toBeNull();
    expect(toNormalizedPoint({ x: -5, y: 160 }, rect)).toBeNull();
  });

  it('sempre devolve valores entre 0 e 1 com no máximo 5 casas decimais', () => {
    const rect = containRect({ width: 333, height: 187.3125 }, image);
    for (let i = 0; i <= 50; i++) {
      const point = toNormalizedPoint({ x: (i / 50) * 333, y: ((50 - i) / 50) * 187.3125 }, rect);
      expect(point).not.toBeNull();
      expect(isNormalized(point!)).toBe(true);
      expect(Number(point!.x.toFixed(5))).toBe(point!.x);
      expect(Number(point!.y.toFixed(5))).toBe(point!.y);
    }
  });

  it('tolera meio pixel na borda (arredondamento do toque)', () => {
    const rect = containRect({ width: 400, height: 225 }, image);
    expect(toNormalizedPoint({ x: 400.4, y: -0.3 }, rect)).toEqual({ x: 1, y: 0 });
  });

  it('não converte enquanto o layout ainda não foi medido', () => {
    const rect = containRect({ width: 0, height: 0 }, image);
    expect(toNormalizedPoint({ x: 10, y: 10 }, rect)).toBeNull();
  });
});
