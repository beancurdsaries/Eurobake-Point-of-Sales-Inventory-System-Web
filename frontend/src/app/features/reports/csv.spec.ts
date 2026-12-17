import { toCsv } from './csv';

describe('toCsv', () => {
  it('quotes cells with commas and quotes and starts with a byte order mark', () => {
    const csv = toCsv(['Product', 'Units'], [['Ube "Special", large', 3]]);
    expect(csv.startsWith('﻿')).toBe(true);
    expect(csv).toContain('"Ube ""Special"", large",3');
  });

  it('neutralises cells a spreadsheet would run as formulas', () => {
    expect(toCsv(['A'], [['=HYPERLINK("x")']])).toContain(`"'=HYPERLINK(""x"")"`);
    expect(toCsv(['A'], [[-5]])).toContain('\r\n-5\r\n');
  });
});
