// Contracts of the three REST services. Money arrives as JSON numbers with two decimal places;
// the client converts to integer centavos before doing any arithmetic (see money.ts).

export type Role = 'ADMIN' | 'STAFF';

export interface Employee {
  id: number;
  username: string;
  role: Role;
  status: 'ACTIVE' | 'BLOCKED';
  failedAttempts: number;
  lastLoginAt: string | null;
  createdAt: string;
}

export interface Session {
  token: string;
  expiresAt: string;
  user: Employee;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Product {
  id: number;
  name: string;
  unitPrice: number;
  criticalLevel: number;
  onHand: number;
  lowStock: boolean;
}

export interface Batch {
  id: number;
  productId: number;
  productName: string;
  unitPrice: number;
  receivedOn: string;
  expiresOn: string;
  quantity: number;
  daysLeft: number;
}

export interface Alerts {
  lowStock: Product[];
  expiringSoon: Batch[];
  expiringWithinDays: number;
}

export type MovementKind = 'RECEIVED' | 'REMOVED' | 'SOLD' | 'RETURNED' | 'EXPIRED';

export interface Movement {
  id: number;
  productId: number;
  productName: string;
  batchId: number;
  expiresOn: string;
  kind: MovementKind;
  quantity: number;
  unitPrice: number | null;
  reference: string | null;
  actor: string;
  note: string | null;
  createdAt: string;
}

export type PaymentMethod = 'CASH' | 'CARD';
export type OrderStatus = 'PENDING' | 'PAID' | 'FAILED' | 'REFUNDED';

export interface CardInput {
  number: string;
  expMonth: number;
  expYear: number;
  cvc: string;
  holderName?: string;
}

export interface CheckoutRequest {
  requestId: string;
  lines: { batchId: number; quantity: number }[];
  expectedTotal: number;
  payment: { method: PaymentMethod; cashTendered?: number; card?: CardInput };
}

export interface OrderLine {
  productId: number;
  productName: string;
  batchId: number | null;
  expiresOn: string | null;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface PaymentView {
  method: PaymentMethod;
  status: 'CAPTURED' | 'REFUNDED';
  amount: number;
  tendered: number | null;
  change: number | null;
  cardBrand: string | null;
  cardLast4: string | null;
  authCode: string | null;
  reference: string;
}

export interface Order {
  id: number;
  requestId: string;
  status: OrderStatus;
  cashier: string;
  createdAt: string;
  itemCount: number;
  total: number;
  lines: OrderLine[];
  payment: PaymentView | null;
  refundedAt: string | null;
  refundedBy: string | null;
  refundReason: string | null;
  failureReason: string | null;
}

export interface OrderSummary {
  id: number;
  createdAt: string;
  cashier: string;
  status: OrderStatus;
  itemCount: number;
  total: number;
  method: PaymentMethod | null;
}

export interface SalesSummary {
  from: string;
  to: string;
  orders: number;
  revenue: number;
  averageTicket: number;
  refunds: number;
  refundedAmount: number;
  daily: { date: string; orders: number; revenue: number }[];
  byMethod: { method: PaymentMethod; orders: number; amount: number }[];
  topProducts: ProductSold[];
  byCashier: { cashier: string; orders: number; revenue: number }[];
}

export interface ProductSold {
  productId: number;
  productName: string;
  quantity: number;
  revenue: number;
}

export interface Activity {
  id: number;
  actor: string;
  activity: string;
  createdAt: string;
}

/** RFC 9457 problem body returned by every service. */
export interface Problem {
  status: number;
  title?: string;
  detail?: string;
  code?: string;
  traceId?: string;
  fields?: Record<string, string>;
  [extra: string]: unknown;
}
