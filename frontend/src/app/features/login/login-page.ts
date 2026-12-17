import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthApi } from '../../core/api';
import { Session } from '../../core/models';
import { ApiError, toApiError } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { Brand, Loaves } from '../../shared/brand';

@Component({
  selector: 'eb-login-page',
  imports: [ReactiveFormsModule, Brand, Loaves],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.html',
  styleUrl: './login-page.scss',
})
export class LoginPage {
  /** Bound from the query string by withComponentInputBinding(). */
  readonly next = input<string>();
  readonly reason = input<string>();

  private readonly auth = inject(AuthApi);
  private readonly session = inject(SessionStore);
  private readonly router = inject(Router);

  protected readonly setupMode = signal(false);
  protected readonly busy = signal(false);
  protected readonly error = signal<ApiError | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    username: ['', [Validators.required, Validators.maxLength(64)]],
    password: ['', [Validators.required, Validators.maxLength(128)]],
  });

  constructor() {
    if (this.session.signedIn()) {
      this.router.navigateByUrl('/');
    }
    this.auth.setupStatus().subscribe({
      next: (status) => {
        this.setupMode.set(status.required);
        if (status.required) {
          this.form.controls.username.setValue('admin');
          this.form.controls.password.addValidators(Validators.minLength(10));
        }
      },
      error: () => this.setupMode.set(false),
    });
  }

  protected fillDemo(role: 'admin' | 'cashier'): void {
    // Published sample accounts of the demo profile (see README). Never real credentials.
    this.form.setValue(
      role === 'admin'
        ? { username: 'demo_admin', password: 'Pandesal!26' }
        : { username: 'demo_cashier', password: 'Ensaymada!26' },
    );
  }

  protected submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const { username, password } = this.form.getRawValue();
    this.busy.set(true);
    this.error.set(null);
    const request = this.setupMode()
      ? this.auth.setup(username, password)
      : this.auth.login(username, password);
    request.subscribe({
      next: (session: Session) => {
        this.session.start(session);
        const target =
          this.next() && this.next()!.startsWith('/')
            ? this.next()!
            : session.user.role === 'STAFF'
              ? '/pos'
              : '/';
        this.router.navigateByUrl(target);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(toApiError(e));
        this.form.controls.password.reset();
      },
    });
  }
}
