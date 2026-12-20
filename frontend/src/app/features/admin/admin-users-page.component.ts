import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, map, of, switchMap, tap } from 'rxjs';
import { BadgeComponent } from '../../shared/badge.component';
import { AdminUserPage, AdminUserQuery } from '../user/user.models';
import { UserService } from '../user/user.service';
import { IST, IST_DATE_TIME } from './admin-labels';

const ROLES = ['ROLE_USER', 'ROLE_ADMIN'];
const STATUSES = ['ACTIVE', 'DEACTIVATED'];
const PROVIDERS = ['LOCAL', 'GOOGLE'];

/** Reads the page URL; anything unrecognised is dropped instead of being sent to the API. */
export function parseUserQuery(params: ParamMap): AdminUserQuery {
  const pick = (name: string, allowed: string[]) => {
    const value = params.get(name)?.toUpperCase();
    return value && allowed.includes(value) ? value : undefined;
  };
  const page = Number(params.get('page'));
  return {
    q: params.get('q')?.trim() || undefined,
    role: pick('role', ROLES),
    status: pick('status', STATUSES),
    provider: pick('provider', PROVIDERS),
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

@Component({
  selector: 'app-admin-users-page',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, BadgeComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './admin-users-page.component.html',
  styleUrl: './admin-users-page.component.scss',
})
export class AdminUsersPageComponent implements OnInit {
  private readonly users = inject(UserService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly ist = IST;
  readonly dateTime = IST_DATE_TIME;
  readonly search = new FormControl('', { nonNullable: true });
  readonly filters = new FormGroup({
    role: new FormControl('', { nonNullable: true }),
    status: new FormControl('', { nonNullable: true }),
    provider: new FormControl('', { nonNullable: true }),
  });
  readonly query = signal<AdminUserQuery>({});
  readonly result = signal<AdminUserPage | null>(null);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly rows = computed(() => this.result()?.content ?? []);
  readonly page = computed(() => this.query().page ?? 0);
  readonly filtered = computed(() => {
    const q = this.query();
    return !!(q.q || q.role || q.status || q.provider);
  });

  ngOnInit(): void {
    this.search.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((term) => this.navigate({ q: term.trim() || null }));

    this.route.queryParamMap
      .pipe(
        map((params) => parseUserQuery(params)),
        tap((query) => {
          this.query.set(query);
          this.search.setValue(query.q ?? '', { emitEvent: false });
          this.filters.setValue(
            { role: query.role ?? '', status: query.status ?? '', provider: query.provider ?? '' },
            { emitEvent: false },
          );
          this.loading.set(true);
          this.error.set('');
        }),
        switchMap((query) =>
          this.users.searchUsers(query).pipe(
            catchError((e: { message?: string }) => {
              this.error.set(e.message || 'Could not load users.');
              return of(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) this.result.set(page);
      });
  }

  applyFilters(): void {
    const { role, status, provider } = this.filters.getRawValue();
    this.navigate({ role: role || null, status: status || null, provider: provider || null });
  }
  clearAll(): void {
    this.navigate({ q: null, role: null, status: null, provider: null });
  }
  go(page: number): void {
    this.navigate({ page: page > 0 ? page : null }, false);
  }
  retry(): void {
    this.navigate({}, false);
  }

  private navigate(change: Record<string, unknown>, resetPage = true): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: resetPage ? { page: null, ...change } : change,
      queryParamsHandling: 'merge',
    });
  }
}
