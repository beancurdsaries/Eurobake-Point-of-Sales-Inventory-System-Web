import { Injectable, computed, signal } from '@angular/core';
import { Employee, Session } from './models';

const STORAGE_KEY = 'eurobake.session';

/**
 * The signed-in employee and their bearer token. Kept in sessionStorage, so each browser tab
 * is its own register (like separate POS windows in the desktop app) and closing it signs out.
 */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly session = signal<Session | null>(SessionStore.restore());
  private expiryTimer?: ReturnType<typeof setTimeout>;

  readonly user = computed<Employee | null>(() => this.session()?.user ?? null);
  readonly token = computed(() => this.session()?.token ?? null);
  readonly signedIn = computed(() => this.session() !== null);
  readonly isAdmin = computed(() => this.user()?.role === 'ADMIN');

  /** Called with the reason when the session ends on its own (expiry). */
  onExpired: (() => void) | null = null;

  constructor() {
    this.scheduleExpiry();
  }

  start(session: Session): void {
    this.session.set(session);
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    this.scheduleExpiry();
  }

  end(): void {
    this.session.set(null);
    sessionStorage.removeItem(STORAGE_KEY);
    clearTimeout(this.expiryTimer);
  }

  hasRole(...roles: string[]): boolean {
    const role = this.user()?.role;
    return role !== undefined && roles.includes(role);
  }

  private scheduleExpiry(): void {
    clearTimeout(this.expiryTimer);
    const current = this.session();
    if (!current) {
      return;
    }
    const remaining = Date.parse(current.expiresAt) - Date.now();
    // setTimeout overflows beyond ~24.8 days; tokens last one shift, so this is plenty.
    this.expiryTimer = setTimeout(
      () => {
        this.end();
        this.onExpired?.();
      },
      Math.max(0, Math.min(remaining, 2_000_000_000)),
    );
  }

  static restore(): Session | null {
    try {
      const raw = sessionStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return null;
      }
      const session = JSON.parse(raw) as Session;
      return Date.parse(session.expiresAt) > Date.now() ? session : null;
    } catch {
      return null;
    }
  }
}
