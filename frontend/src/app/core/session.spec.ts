import { TestBed } from '@angular/core/testing';
import { Session } from './models';
import { SessionStore } from './session';

function session(minutes: number, role: 'ADMIN' | 'STAFF' = 'STAFF'): Session {
  return {
    token: 'header.payload.signature',
    expiresAt: new Date(Date.now() + minutes * 60_000).toISOString(),
    user: {
      id: 7,
      username: 'demo_cashier',
      role,
      status: 'ACTIVE',
      failedAttempts: 0,
      lastLoginAt: null,
      createdAt: '2026-01-01T00:00:00Z',
    },
  };
}

describe('SessionStore', () => {
  afterEach(() => {
    sessionStorage.clear();
    vi.useRealTimers();
  });

  it('keeps the session in this tab only and restores it after a reload', () => {
    TestBed.inject(SessionStore).start(session(30, 'ADMIN'));
    expect(SessionStore.restore()?.user.username).toBe('demo_cashier');

    TestBed.resetTestingModule();
    const reloaded = TestBed.inject(SessionStore);
    expect(reloaded.signedIn()).toBe(true);
    expect(reloaded.isAdmin()).toBe(true);
    expect(reloaded.hasRole('ADMIN', 'STAFF')).toBe(true);
  });

  it('ignores an expired stored session', () => {
    sessionStorage.setItem('eurobake.session', JSON.stringify(session(-1)));
    expect(SessionStore.restore()).toBeNull();
  });

  it('signs out by itself when the token expires', () => {
    vi.useFakeTimers();
    const store = TestBed.inject(SessionStore);
    const expired = vi.fn();
    store.onExpired = expired;
    store.start(session(1));
    vi.advanceTimersByTime(61_000);
    expect(store.signedIn()).toBe(false);
    expect(expired).toHaveBeenCalledOnce();
  });
});
