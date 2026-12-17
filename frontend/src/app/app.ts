import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { SessionStore } from './core/session';
import { ToastService } from './core/toast';
import { Toasts } from './shared/toasts';

@Component({
  selector: 'eb-root',
  imports: [RouterOutlet, Toasts],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<router-outlet /><eb-toasts />`,
})
export class App {
  constructor() {
    const session = inject(SessionStore);
    const router = inject(Router);
    const toasts = inject(ToastService);
    session.onExpired = () => {
      toasts.info('Your shift session ended. Sign in again to continue.');
      router.navigate(['/login'], { queryParams: { reason: 'expired' } });
    };
  }
}
