// Client-side card checks give the cashier instant feedback. The server repeats every check;
// the browser never decides whether a payment is valid.

export function cardDigits(number: string): string {
  return number.replace(/[\s-]/g, '');
}

export function passesLuhn(number: string): boolean {
  const digits = cardDigits(number);
  if (!/^\d{12,19}$/.test(digits)) {
    return false;
  }
  let sum = 0;
  let double = false;
  for (let i = digits.length - 1; i >= 0; i--) {
    let d = digits.charCodeAt(i) - 48;
    if (double) {
      d *= 2;
      if (d > 9) {
        d -= 9;
      }
    }
    sum += d;
    double = !double;
  }
  return sum % 10 === 0;
}

export function cardBrand(number: string): string {
  const d = cardDigits(number);
  if (d.startsWith('4')) return 'Visa';
  if (/^3[47]/.test(d)) return 'Amex';
  const two = Number(d.slice(0, 2));
  const four = Number(d.slice(0, 4));
  if ((two >= 51 && two <= 55) || (four >= 2221 && four <= 2720)) return 'Mastercard';
  if (d.startsWith('35')) return 'JCB';
  return '';
}

/** Groups digits in fours as the cashier types: "4242424242" -> "4242 4242 42". */
export function formatCardNumber(number: string): string {
  return cardDigits(number)
    .replace(/\D/g, '')
    .slice(0, 19)
    .replace(/(\d{4})(?=\d)/g, '$1 ');
}

/** Simulated gateway test cards, shown on the register in demo mode. */
export const TEST_CARDS = [
  { number: '4242 4242 4242 4242', outcome: 'Approved (Visa)' },
  { number: '5555 5555 5555 4444', outcome: 'Approved (Mastercard)' },
  { number: '4000 0000 0000 0002', outcome: 'Declined' },
  { number: '4000 0000 0000 9995', outcome: 'Insufficient funds' },
  { number: '4000 0000 0000 0119', outcome: 'Network outage' },
] as const;
