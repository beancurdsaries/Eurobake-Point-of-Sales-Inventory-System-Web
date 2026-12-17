import { Batch } from '../../core/models';
import { Cart } from './cart';

function batch(overrides: Partial<Batch> = {}): Batch {
  return {
    id: 1,
    productId: 10,
    productName: 'Pandesal',
    unitPrice: 0.1,
    receivedOn: '2026-06-01',
    expiresOn: '2026-06-03',
    quantity: 30,
    daysLeft: 2,
    ...overrides,
  };
}

describe('Cart', () => {
  let cart: Cart;

  beforeEach(() => {
    cart = new Cart();
  });

  it('totals in exact centavos', () => {
    cart.add(batch({ unitPrice: 0.1 }), 3);
    cart.add(batch({ id: 2, unitPrice: 0.2 }), 1);
    expect(cart.total()).toBe(50);
    expect(cart.itemCount()).toBe(4);
  });

  it('merges repeated adds of the same batch', () => {
    cart.add(batch(), 2);
    cart.add(batch(), 3);
    expect(cart.lines()).toHaveLength(1);
    expect(cart.lines()[0].quantity).toBe(5);
  });

  it('refuses to oversell a batch', () => {
    expect(cart.add(batch({ quantity: 4 }), 5)).toContain('Only 4');
    cart.add(batch({ quantity: 4 }), 3);
    expect(cart.setQuantity(1, 9)).toContain('Only 4');
    expect(cart.lines()[0].quantity).toBe(3);
  });

  it('rejects fractional and zero quantities, and removes a line set to zero', () => {
    expect(cart.add(batch(), 1.5)).not.toBeNull();
    expect(cart.add(batch(), 0)).not.toBeNull();
    cart.add(batch(), 2);
    cart.setQuantity(1, 0);
    expect(cart.empty()).toBe(true);
  });

  it('gives a new request id whenever the cart changes, so a changed cart is a new sale', () => {
    const first = cart.requestId();
    cart.add(batch(), 1);
    const second = cart.requestId();
    expect(second).not.toBe(first);
    cart.setQuantity(1, 2);
    expect(cart.requestId()).not.toBe(second);
  });

  it('works out change only when the tender covers the total', () => {
    cart.add(batch({ unitPrice: 12.5 }), 2);
    expect(cart.changeFor(2000)).toBeNull();
    expect(cart.changeFor(2500)).toBe(0);
    expect(cart.changeFor(5000)).toBe(2500);
    expect(cart.changeFor(null)).toBeNull();
  });
});
