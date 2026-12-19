import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { UserSummary } from '../user/user.models';
import { UserService } from '../user/user.service';

@Component({
  selector: 'app-admin-users-page',
  imports: [DatePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-users-page.component.html',
  styleUrl: './admin-users-page.component.scss',
})
export class AdminUsersPageComponent implements OnInit {
  private readonly usersService = inject(UserService);
  readonly users = signal<UserSummary[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly page = signal(0);
  readonly pageSize = 25;

  ngOnInit(): void {
    this.load(0);
  }

  load(page: number): void {
    this.page.set(page);
    this.loading.set(true);
    this.error.set('');
    this.usersService.listUsers(page, this.pageSize).subscribe({
      next: (users) => {
        this.users.set(users);
        this.loading.set(false);
      },
      error: (error: { message?: string }) => {
        this.error.set(error.message || 'Could not load users.');
        this.loading.set(false);
      },
    });
  }

  hasNextPage(): boolean {
    return this.users().length === this.pageSize;
  }
}
