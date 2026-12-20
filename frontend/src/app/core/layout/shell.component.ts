import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthState } from '../services/auth-state.service';
import { ToastService } from '../services/toast.service';
import { AuthService } from '../../features/auth/auth.service';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss',
})
export class ShellComponent {
  readonly auth = inject(AuthState);
  readonly toast = inject(ToastService);
  readonly menuOpen = signal(false);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  logout(): void {
    this.authService.logout().subscribe({
      next: () => this.finishLogout('You are signed out'),
      error: () => this.finishLogout('Signed out here, but the server could not revoke the session.'),
    });
  }

  private finishLogout(message: string): void {
    this.auth.clear();
    this.menuOpen.set(false);
    this.toast.show(message);
    void this.router.navigateByUrl('/');
  }
}
