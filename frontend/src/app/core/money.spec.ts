import { formatPeso, parseCash, toCentavos, toPesos } from './money';

describe('money', () => {
  it('converts pesos to integer centavos without floating point drift', () => {
    expect(toCentavos(0.1) + toCentavos(0.2)).toBe(toCentavos(0.3));
    expect(toCentavos(19.99)).toBe(1999);
    expect(toCentavos('1,250.50')).toBe(125050);
    expect(toCentavos(null)).toBe(0);
    expect(toCentavos('abc')).toBeNaN();
  });

  it('converts back to pesos', () => {
    expect(toPesos(125050)).toBe(1250.5);
  });

  it('formats Philippine pesos', () => {
    expect(formatPeso(1250.5)).toBe('₱1,250.50');
    expect(formatPeso(null)).toBe('');
  });

  it('parses what a cashier types as cash received', () => {
    expect(parseCash('500')).toBe(50000);
    expect(parseCash(' 1,000.5 ')).toBe(100050);
    expect(parseCash('12.345')).toBeNull();
    expect(parseCash('-5')).toBeNull();
    expect(parseCash('')).toBeNull();
  });
});
