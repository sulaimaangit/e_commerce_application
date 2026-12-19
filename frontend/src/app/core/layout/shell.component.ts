import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthState } from '../services/auth-state.service';
import { ToastService } from '../services/toast.service';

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
  private readonly router = inject(Router);
  logout(): void {
    this.auth.clear();
    this.menuOpen.set(false);
    this.toast.show('You are signed out');
    void this.router.navigateByUrl('/');
  }
}
