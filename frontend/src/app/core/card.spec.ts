import { TEST_CARDS, cardBrand, formatCardNumber, passesLuhn } from './card';

describe('card', () => {
  it('accepts every simulated gateway test card', () => {
    for (const card of TEST_CARDS) {
      expect(passesLuhn(card.number)).toBe(true);
    }
  });

  it('rejects a mistyped digit and impossible lengths', () => {
    expect(passesLuhn('4242 4242 4242 4241')).toBe(false);
    expect(passesLuhn('4242')).toBe(false);
    expect(passesLuhn('4242-4242-4242-424x')).toBe(false);
  });

  it('detects the brand from the prefix', () => {
    expect(cardBrand('4242')).toBe('Visa');
    expect(cardBrand('5555 5555')).toBe('Mastercard');
    expect(cardBrand('2221 0000')).toBe('Mastercard');
    expect(cardBrand('3782')).toBe('Amex');
    expect(cardBrand('9999')).toBe('');
  });

  it('groups digits in fours as the cashier types', () => {
    expect(formatCardNumber('4242424242')).toBe('4242 4242 42');
    expect(formatCardNumber('4242-4242-4242-4242')).toBe('4242 4242 4242 4242');
  });
});
