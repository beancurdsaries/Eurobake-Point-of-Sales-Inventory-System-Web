import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, forkJoin, map } from 'rxjs';
import {
  Activity,
  Alerts,
  Batch,
  CheckoutRequest,
  Employee,
  Movement,
  MovementKind,
  Order,
  OrderStatus,
  OrderSummary,
  Page,
  Product,
  ProductSold,
  Role,
  SalesSummary,
  Session,
} from './models';

/** Drops empty values so optional filters do not reach the server as "undefined". */
function params(values: Record<string, string | number | null | undefined>): HttpParams {
  let result = new HttpParams();
  for (const [key, value] of Object.entries(values)) {
    if (value !== null && value !== undefined && value !== '') {
      result = result.set(key, String(value));
    }
  }
  return result;
}

@Injectable({ providedIn: 'root' })
export class AuthApi {
  private readonly http = inject(HttpClient);

  login(username: string, password: string): Observable<Session> {
    return this.http.post<Session>('/api/auth/login', { username, password });
  }

  setupStatus(): Observable<{ required: boolean }> {
    return this.http.get<{ required: boolean }>('/api/auth/setup');
  }

  setup(username: string, password: string): Observable<Session> {
    return this.http.post<Session>('/api/auth/setup', { username, password });
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.http.put<void>('/api/auth/me/password', { currentPassword, newPassword });
  }

  employees(): Observable<Employee[]> {
    return this.http.get<Employee[]>('/api/auth/employees');
  }

  createEmployee(username: string, password: string, role: Role): Observable<Employee> {
    return this.http.post<Employee>('/api/auth/employees', { username, password, role });
  }

  changeRole(id: number, role: Role): Observable<Employee> {
    return this.http.patch<Employee>(`/api/auth/employees/${id}`, { role });
  }

  setBlocked(id: number, blocked: boolean): Observable<Employee> {
    return this.http.post<Employee>(
      `/api/auth/employees/${id}/${blocked ? 'block' : 'unblock'}`,
      {},
    );
  }

  resetPassword(id: number, password: string): Observable<void> {
    return this.http.put<void>(`/api/auth/employees/${id}/password`, { password });
  }

  deleteEmployee(id: number): Observable<void> {
    return this.http.delete<void>(`/api/auth/employees/${id}`);
  }
}

export interface ProductInput {
  name: string;
  unitPrice: number;
  criticalLevel: number;
}

@Injectable({ providedIn: 'root' })
export class InventoryApi {
  private readonly http = inject(HttpClient);

  products(q = ''): Observable<Product[]> {
    return this.http.get<Product[]>('/api/inventory/products', { params: params({ q }) });
  }

  createProduct(input: ProductInput): Observable<Product> {
    return this.http.post<Product>('/api/inventory/products', input);
  }

  updateProduct(id: number, input: ProductInput): Observable<Product> {
    return this.http.put<Product>(`/api/inventory/products/${id}`, input);
  }

  archiveProduct(id: number): Observable<void> {
    return this.http.delete<void>(`/api/inventory/products/${id}`);
  }

  batches(productId: number): Observable<Batch[]> {
    return this.http.get<Batch[]>(`/api/inventory/products/${productId}/batches`);
  }

  receive(
    productId: number,
    receivedOn: string,
    expiresOn: string,
    quantity: number,
    note?: string,
  ): Observable<Batch> {
    return this.http.post<Batch>(`/api/inventory/products/${productId}/batches`, {
      receivedOn,
      expiresOn,
      quantity,
      note,
    });
  }

  remove(batchId: number, quantity: number, reason: string): Observable<Batch> {
    return this.http.post<Batch>(`/api/inventory/batches/${batchId}/removals`, {
      quantity,
      reason,
    });
  }

  sellable(q = '', limit = 100): Observable<Batch[]> {
    return this.http.get<Batch[]>('/api/inventory/batches/sellable', {
      params: params({ q, limit }),
    });
  }

  alerts(): Observable<Alerts> {
    return this.http.get<Alerts>('/api/inventory/alerts');
  }

  sweep(): Observable<{ batches: number; units: number }> {
    return this.http.post<{ batches: number; units: number }>('/api/inventory/expiry-sweep', {});
  }

  movements(filter: {
    productId?: number;
    kind?: MovementKind;
    page?: number;
    size?: number;
  }): Observable<Page<Movement>> {
    return this.http.get<Page<Movement>>('/api/inventory/movements', {
      params: params({ ...filter }),
    });
  }
}

@Injectable({ providedIn: 'root' })
export class SalesApi {
  private readonly http = inject(HttpClient);

  checkout(request: CheckoutRequest): Observable<Order> {
    return this.http.post<Order>('/api/sales/checkout', request);
  }

  orders(filter: {
    from?: string;
    to?: string;
    status?: OrderStatus | '';
    cashier?: string;
    page?: number;
    size?: number;
  }): Observable<Page<OrderSummary>> {
    return this.http.get<Page<OrderSummary>>('/api/sales/orders', {
      params: params({ ...filter }),
    });
  }

  order(id: number): Observable<Order> {
    return this.http.get<Order>(`/api/sales/orders/${id}`);
  }

  refund(id: number, reason: string): Observable<Order> {
    return this.http.post<Order>(`/api/sales/orders/${id}/refund`, { reason });
  }

  summary(from: string, to: string): Observable<SalesSummary> {
    return this.http.get<SalesSummary>('/api/sales/reports/summary', {
      params: params({ from, to }),
    });
  }

  productsSold(from: string, to: string): Observable<ProductSold[]> {
    return this.http.get<ProductSold[]>('/api/sales/reports/products', {
      params: params({ from, to }),
    });
  }
}

export interface ActivityEntry extends Activity {
  service: 'auth' | 'inventory' | 'sales';
}

/** Each service keeps its own trail; this merges the newest entries of all three. */
@Injectable({ providedIn: 'root' })
export class ActivityApi {
  private readonly http = inject(HttpClient);

  recent(size = 100): Observable<ActivityEntry[]> {
    const services = ['auth', 'inventory', 'sales'] as const;
    return forkJoin(
      services.map((service) =>
        this.http
          .get<Page<Activity>>(`/api/${service}/activity`, { params: params({ size }) })
          .pipe(map((page) => page.content.map((entry) => ({ ...entry, service })))),
      ),
    ).pipe(
      map((lists) =>
        lists
          .flat()
          .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt))
          .slice(0, size),
      ),
    );
  }
}
