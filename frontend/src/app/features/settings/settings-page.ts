import { HttpClient } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { AuthApi } from '../../core/api';
import { ApiError, toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { ToastService } from '../../core/toast';

function matching(group: AbstractControl): ValidationErrors | null {
  return group.get('newPassword')?.value === group.get('confirm')?.value
    ? null
    : { mismatch: true };
}

@Component({
  selector: 'eb-settings-page',
  imports: [ReactiveFormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page-head">
      <div>
        <span class="eyebrow">Account</span>
        <h1>Settings</h1>
      </div>
    </div>
    <section class="panel">
      <div class="panel-head">
        <h2>Change password</h2>
        <span class="muted">Signed in as {{ session.user()?.username }}</span>
      </div>
      <form class="panel-body form" [formGroup]="form" (ngSubmit)="save()">
        <label class="field"
          ><span>Current password</span
          ><input type="password" formControlName="currentPassword" autocomplete="current-password"
        /></label>
        <label class="field"
          ><span>New password (at least 10 characters)</span
          ><input type="password" formControlName="newPassword" autocomplete="new-password"
        /></label>
        <label class="field"
          ><span>Repeat new password</span
          ><input type="password" formControlName="confirm" autocomplete="new-password"
        /></label>
        @if (form.hasError('mismatch') && form.get('confirm')?.touched) {
          <p class="alert" role="alert">The new passwords do not match.</p>
        }
        @if (error(); as e) {
          <p class="alert" role="alert">{{ e.message }}</p>
        }
        <button type="submit" class="btn btn-primary" [disabled]="form.invalid || busy()">
          Change password
        </button>
      </form>
    </section>
    <section class="panel about">
      <div class="panel-head"><h2>About this build</h2></div>
      <dl class="panel-body">
        <dt>Version</dt>
        <dd>{{ build()?.version ?? 'development' }}</dd>
        <dt>Commit</dt>
        <dd class="mono">{{ build()?.commit ?? '–' }}</dd>
        <dt>Built</dt>
        <dd>{{ build()?.builtAt ?? '–' }}</dd>
      </dl>
    </section>
  `,
  styles: `
    .form {
      display: grid;
      gap: var(--eb-space-4);
      max-width: 420px;
    }
    .panel {
      max-width: 640px;
      margin-bottom: var(--eb-space-5);
    }
    .about dl {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: var(--eb-space-2) var(--eb-space-5);
      margin: 0;
    }
    dt {
      color: var(--eb-muted);
      font-weight: 600;
    }
    dd {
      margin: 0;
    }
  `,
})
export class SettingsPage {
  protected readonly session = inject(SessionStore);
  private readonly api = inject(AuthApi);
  private readonly toasts = inject(ToastService);

  /** Written by the Gulp buildInfo task before each build. */
  protected readonly build = toSignal(
    inject(HttpClient)
      .get<{ version: string; commit: string; builtAt: string }>('/build-info.json')
      .pipe(catchError(() => of(null))),
  );
  protected readonly busy = signal(false);
  protected readonly error = signal<ApiError | null>(null);
  protected readonly form = inject(FormBuilder).nonNullable.group(
    {
      currentPassword: ['', Validators.required],
      newPassword: ['', [Validators.required, Validators.minLength(10)]],
      confirm: ['', Validators.required],
    },
    { validators: matching },
  );

  protected save(): void {
    const v = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    this.api.changePassword(v.currentPassword, v.newPassword).subscribe({
      next: () => {
        this.busy.set(false);
        this.form.reset();
        this.toasts.success('Password changed.');
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(toApiError(e));
      },
    });
  }
}
