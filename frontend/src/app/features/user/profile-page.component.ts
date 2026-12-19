import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-profile-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './profile-page.component.html',
  styleUrl: './profile-page.component.scss',
})
export class ProfilePageComponent implements OnInit {
  private readonly service = inject(AuthService);
  readonly profile = signal<{ name: string; email: string } | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit() {
    this.service.me().subscribe({
      next: (u) => {
        this.profile.set(u);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
}
