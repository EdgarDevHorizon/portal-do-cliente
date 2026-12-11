/** Leitura de valores e datas digitados nos formulários (orçamento e projeto). */

/** "1.234,56", "1234.56", "R$ 90" para centavos. null se inválido ou não positivo. */
export function parseAmountToCents(input: string): number | null {
  const raw = input.replace(/R\$/i, '').replace(/\s/g, '');
  if (!raw) return null;
  let normalized: string;
  if (raw.includes(',')) {
    normalized = raw.replace(/\./g, '').replace(',', '.');
  } else if (/^\d{1,3}(\.\d{3})+$/.test(raw)) {
    normalized = raw.replace(/\./g, '');
  } else {
    normalized = raw;
  }
  if (!/^\d+(\.\d{1,2})?$/.test(normalized)) return null;
  const cents = Math.round(Number(normalized) * 100);
  return cents > 0 ? cents : null;
}

/** "20/12/2026" ou "2026-12-20" para "2026-12-20". null se a data não existe. */
export function parseDateInput(input: string): string | null {
  const value = input.trim();
  let y: number;
  let m: number;
  let d: number;
  const br = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(value);
  const iso = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (br) {
    [d, m, y] = [Number(br[1]), Number(br[2]), Number(br[3])];
  } else if (iso) {
    [y, m, d] = [Number(iso[1]), Number(iso[2]), Number(iso[3])];
  } else {
    return null;
  }
  const date = new Date(Date.UTC(y, m - 1, d));
  if (date.getUTCFullYear() !== y || date.getUTCMonth() !== m - 1 || date.getUTCDate() !== d) {
    return null;
  }
  return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
}
