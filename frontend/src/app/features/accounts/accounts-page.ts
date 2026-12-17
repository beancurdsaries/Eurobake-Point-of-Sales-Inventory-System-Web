import { DatePipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { AuthApi } from '../../core/api';
import { Employee, Role } from '../../core/models';
import { toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'eb-accounts-page',
  imports: [ReactiveFormsModule, DatePipe, Icon],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Administration</span>
        <h1>Employee accounts</h1>
      </div>
      <span class="spacer"></span>
      <button type="button" class="btn btn-primary" (click)="openCreate()">
        <eb-icon name="plus" [size]="18" /> New account
      </button>
    </div>

    <section class="panel">
      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th scope="col">Username</th>
              <th scope="col">Role</th>
              <th scope="col">Status</th>
              <th scope="col">Last sign-in</th>
              <th><span class="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            @for (e of employees(); track e.id) {
              <tr>
                <td>
                  {{ e.username }}
                  @if (e.id === me()) {
                    <span class="badge badge-muted">you</span>
                  }
                </td>
                <td>
                  <select
                    class="input role"
                    [value]="e.role"
                    (change)="changeRole(e, $any($event.target).value)"
                    [disabled]="e.id === me()"
                    [attr.aria-label]="'Role of ' + e.username"
                  >
                    <option value="ADMIN">Administrator</option>
                    <option value="STAFF">Cashier</option>
                  </select>
                </td>
                <td>
                  <span class="badge" [class.badge-danger]="e.status === 'BLOCKED'">{{
                    e.status === 'BLOCKED' ? 'blocked' : 'active'
                  }}</span>
                  @if (e.failedAttempts && e.status === 'ACTIVE') {
                    <small class="muted">{{ e.failedAttempts }} failed</small>
                  }
                </td>
                <td class="muted">
                  {{ e.lastLoginAt ? (e.lastLoginAt | date: 'd MMM y, h:mm a') : 'never' }}
                </td>
                <td class="num actions">
                  @if (e.id !== me()) {
                    <button type="button" class="btn btn-ghost btn-sm" (click)="toggleBlock(e)">
                      {{ e.status === 'BLOCKED' ? 'Unblock' : 'Block' }}
                    </button>
                    <button type="button" class="btn btn-ghost btn-sm" (click)="openReset(e)">
                      Reset password
                    </button>
                    <button
                      type="button"
                      class="btn btn-danger btn-sm"
                      (click)="remove(e)"
                      [attr.aria-label]="'Delete ' + e.username"
                    >
                      <eb-icon name="trash" [size]="16" />
                    </button>
                  }
                </td>
              </tr>
            } @empty {
              <tr>
                <td colspan="5" class="empty">Loading…</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </section>
    <p class="muted note">
      Cashiers are blocked after three wrong passwords in a row. Administrators are never locked
      out, so the bakery always has a way back in.
    </p>

    <dialog #createDialog class="modal" aria-labelledby="create-title">
      <form [formGroup]="createForm" (ngSubmit)="create()">
        <header><h2 id="create-title">New account</h2></header>
        <div class="body form-grid">
          <label class="field"
            ><span>Username</span><input formControlName="username" autocomplete="off"
          /></label>
          <label class="field">
            <span>Role</span>
            <select formControlName="role">
              <option value="STAFF">Cashier</option>
              <option value="ADMIN">Administrator</option>
            </select>
          </label>
          <label class="field wide"
            ><span>Password (at least 10 characters)</span
            ><input type="password" formControlName="password" autocomplete="new-password"
          /></label>
        </div>
        <footer>
          <button type="button" class="btn btn-ghost" (click)="createDialog.close()">Cancel</button>
          <button type="submit" class="btn btn-primary" [disabled]="createForm.invalid">
            Create
          </button>
        </footer>
      </form>
    </dialog>

    <dialog #resetDialog class="modal" aria-labelledby="reset-title">
      <form [formGroup]="resetForm" (ngSubmit)="reset()">
        <header>
          <h2 id="reset-title">Reset password for {{ resetting()?.username }}</h2>
        </header>
        <div class="body">
          <label class="field"
            ><span>New password (at least 10 characters)</span
            ><input type="password" formControlName="password" autocomplete="new-password"
          /></label>
          <p class="muted">This also unblocks the account.</p>
        </div>
        <footer>
          <button type="button" class="btn btn-ghost" (click)="resetDialog.close()">Cancel</button>
          <button type="submit" class="btn btn-primary" [disabled]="resetForm.invalid">
            Reset
          </button>
        </footer>
      </form>
    </dialog>
  `,
  styles: `
    .role {
      min-height: 34px;
      width: auto;
    }
    .actions {
      white-space: nowrap;
    }
    .note {
      margin-top: var(--eb-space-4);
      font-size: 0.9rem;
    }
    .wide {
      grid-column: 1 / -1;
    }
    td small {
      display: block;
    }
  `,
})
export class AccountsPage {
  private readonly api = inject(AuthApi);
  private readonly session = inject(SessionStore);
  private readonly toasts = inject(ToastService);
  private readonly fb = inject(FormBuilder).nonNullable;

  protected readonly employees = signal<Employee[]>([]);
  protected readonly resetting = signal<Employee | null>(null);
  protected readonly me = () => this.session.user()?.id;

  private readonly createDialog = viewChild.required<ElementRef<HTMLDialogElement>>('createDialog');
  private readonly resetDialog = viewChild.required<ElementRef<HTMLDialogElement>>('resetDialog');

  protected readonly createForm = this.fb.group({
    username: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9._-]{3,40}$/)]],
    password: ['', [Validators.required, Validators.minLength(10)]],
    role: ['STAFF' as Role, Validators.required],
  });
  protected readonly resetForm = this.fb.group({
    password: ['', [Validators.required, Validators.minLength(10)]],
  });

  constructor() {
    this.load();
  }

  private load(): void {
    this.api.employees().subscribe({
      next: (rows) => this.employees.set(rows),
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  private replace(updated: Employee): void {
    this.employees.update((rows) => rows.map((e) => (e.id === updated.id ? updated : e)));
  }

  protected openCreate(): void {
    this.createForm.reset({ username: '', password: '', role: 'STAFF' });
    this.createDialog().nativeElement.showModal();
  }

  protected create(): void {
    const v = this.createForm.getRawValue();
    this.api.createEmployee(v.username, v.password, v.role).subscribe({
      next: (e) => {
        this.createDialog().nativeElement.close();
        this.toasts.success(`Account ${e.username} created.`);
        this.load();
      },
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  protected changeRole(employee: Employee, role: Role): void {
    this.api.changeRole(employee.id, role).subscribe({
      next: (e) => {
        this.replace(e);
        this.toasts.success(
          `${e.username} is now ${e.role === 'ADMIN' ? 'an administrator' : 'a cashier'}.`,
        );
      },
      error: (e) => {
        this.toasts.error(toApiError(e));
        this.load();
      },
    });
  }

  protected toggleBlock(employee: Employee): void {
    this.api.setBlocked(employee.id, employee.status !== 'BLOCKED').subscribe({
      next: (e) => this.replace(e),
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  protected openReset(employee: Employee): void {
    this.resetting.set(employee);
    this.resetForm.reset({ password: '' });
    this.resetDialog().nativeElement.showModal();
  }

  protected reset(): void {
    const employee = this.resetting();
    if (!employee) {
      return;
    }
    this.api.resetPassword(employee.id, this.resetForm.getRawValue().password).subscribe({
      next: () => {
        this.resetDialog().nativeElement.close();
        this.toasts.success(`Password reset for ${employee.username}.`);
        this.load();
      },
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }

  protected remove(employee: Employee): void {
    if (!confirm(`Delete the account ${employee.username}? This cannot be undone.`)) {
      return;
    }
    this.api.deleteEmployee(employee.id).subscribe({
      next: () => {
        this.employees.update((rows) => rows.filter((e) => e.id !== employee.id));
        this.toasts.success(`Account ${employee.username} deleted.`);
      },
      error: (e) => this.toasts.error(toApiError(e)),
    });
  }
}
