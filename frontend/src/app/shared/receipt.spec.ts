import { TestBed } from '@angular/core/testing';
import { Order } from '../core/models';
import { Receipt } from './receipt';

function order(overrides: Partial<Order> = {}): Order {
  return {
    id: 42,
    requestId: '5f0c2c1e-0000-4000-8000-000000000042',
    status: 'PAID',
    cashier: 'demo_cashier',
    createdAt: '2026-06-01T08:30:00Z',
    itemCount: 3,
    total: 85,
    lines: [
      {
        productId: 1,
        productName: 'Pandesal',
        batchId: 1,
        expiresOn: '2026-06-03',
        quantity: 2,
        unitPrice: 5,
        lineTotal: 10,
      },
      {
        productId: 2,
        productName: 'Ensaymada',
        batchId: 2,
        expiresOn: '2026-06-03',
        quantity: 1,
        unitPrice: 75,
        lineTotal: 75,
      },
    ],
    payment: {
      method: 'CASH',
      status: 'CAPTURED',
      amount: 85,
      tendered: 100,
      change: 15,
      cardBrand: null,
      cardLast4: null,
      authCode: null,
      reference: 'CASH-42',
    },
    refundedAt: null,
    refundedBy: null,
    refundReason: null,
    failureReason: null,
    ...overrides,
  };
}

describe('Receipt', () => {
  function render(o: Order): HTMLElement {
    const fixture = TestBed.createComponent(Receipt);
    fixture.componentRef.setInput('order', o);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('lists lines, total, cash and change', () => {
    const text = render(order()).textContent ?? '';
    expect(text).toContain('Pandesal');
    expect(text).toContain('2 × ₱5.00');
    expect(text).toContain('₱85.00');
    expect(text).toContain('Change');
    expect(text).toContain('₱15.00');
  });

  it('shows only the card brand and last four digits', () => {
    const text =
      render(
        order({
          payment: {
            method: 'CARD',
            status: 'CAPTURED',
            amount: 85,
            tendered: null,
            change: null,
            cardBrand: 'Visa',
            cardLast4: '4242',
            authCode: 'A1B2C3',
            reference: 'ch_1',
          },
        }),
      ).textContent ?? '';
    expect(text).toContain('Visa ****4242');
    expect(text).toContain('A1B2C3');
    expect(text).not.toContain('Change');
  });

  it('stamps refunded orders', () => {
    const text =
      render(
        order({
          status: 'REFUNDED',
          refundedAt: '2026-06-02T00:00:00Z',
          refundReason: 'Wrong item',
        }),
      ).textContent ?? '';
    expect(text).toContain('REFUNDED');
    expect(text).toContain('Wrong item');
  });
});
