// Floating point cannot represent most peso amounts exactly (0.1 + 0.2 !== 0.3), so the register
// does all arithmetic in integer centavos and converts only for display and for the API.

export type Centavos = number;

export function toCentavos(pesos: number | string | null | undefined): Centavos {
  if (pesos === null || pesos === undefined || pesos === '') {
    return 0;
  }
  const value = typeof pesos === 'string' ? Number(pesos.replace(/,/g, '')) : pesos;
  if (!Number.isFinite(value)) {
    return NaN;
  }
  return Math.round(value * 100);
}

export function toPesos(centavos: Centavos): number {
  return centavos / 100;
}

const formatter = new Intl.NumberFormat('en-PH', {
  style: 'currency',
  currency: 'PHP',
  minimumFractionDigits: 2,
});

export function formatPeso(pesos: number | null | undefined): string {
  return pesos === null || pesos === undefined || Number.isNaN(pesos)
    ? ''
    : formatter.format(pesos);
}

/** Accepts what a cashier types for cash received: digits with up to two decimals. */
export function parseCash(text: string): Centavos | null {
  const trimmed = text.trim().replace(/,/g, '');
  if (!/^\d{1,9}(\.\d{1,2})?$/.test(trimmed)) {
    return null;
  }
  return toCentavos(trimmed);
}
