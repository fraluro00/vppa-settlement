import { ChangeDetectionStrategy, Component, effect, inject, untracked } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Router } from '@angular/router';
import { LucideLogOut } from '@lucide/angular';
import { AuthService } from './core/auth/auth.service';
import { LiveNotificationsService } from './core/sse/live-notifications.service';
import { NotificationStreamService } from './core/sse/notification-stream.service';
import { ToastComponent } from './core/toast/toast.component';
import { ToastService } from './core/toast/toast.service';

@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive, ToastComponent, LucideLogOut],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly stream = inject(NotificationStreamService);
  private readonly toast = inject(ToastService);

  constructor() {
    inject(LiveNotificationsService); // convierte los avisos del stream en toasts agrupados

    // El stream de avisos vive mientras haya sesión.
    effect(() => {
      if (this.auth.isAuthenticated()) untracked(() => this.stream.connect());
      else this.stream.disconnect();
    });

    // Si la sesión termina por caducidad (token vencido o rechazado por el servidor): al login.
    effect(() => {
      if (!this.auth.sessionExpired()) return;
      untracked(() => {
        this.toast.info('Tu sesión ha caducado. Inicia sesión de nuevo.');
        void this.router.navigate(['/login']);
      });
    });
  }

  protected logout(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
