import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, signal, untracked } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter } from 'rxjs';
import { AuthState } from '../services/auth-state.service';
import { ToastService } from '../services/toast.service';
import { AuthService } from '../../features/auth/auth.service';
import { Category } from '../models/api.models';
import { TaxonomyService } from '../services/taxonomy.service';
import { ConfirmDialogComponent } from '../../shared/confirm-dialog.component';
import { EmailVerificationBannerComponent } from '../../shared/email-verification-banner.component';
import { LogoComponent } from '../../shared/logo.component';
import { SearchBoxComponent } from '../../shared/search-box.component';
import { CartService } from '../../features/cart/cart.service';

@Component({
  selector: 'app-shell',
  imports: [
    RouterLink,
    RouterLinkActive,
    ConfirmDialogComponent,
    EmailVerificationBannerComponent,
    LogoComponent,
    SearchBoxComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.scss',
})
export class ShellComponent implements OnInit {
  readonly auth = inject(AuthState);
  readonly toast = inject(ToastService);
  readonly menuOpen = signal(false);
  readonly catalogOpen = signal(false);
  /** Active categories; subcategories are only listed for the ones that have them. */
  readonly categories = signal<Category[]>([]);
  /** A few top-level categories as one-click links in the nav bar (wide screens only). */
  readonly quickCategories = computed(() => this.categories().slice(0, 5));
  readonly footerCategories = computed(() => this.categories().slice(0, 6));
  readonly year = new Date().getFullYear();
  /** The first name shown in the header; it follows the profile as soon as it is saved. */
  readonly firstName = computed(() => (this.auth.user()?.name ?? '').trim().split(/\s+/)[0] || 'Account');
  private readonly taxonomy = inject(TaxonomyService);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  readonly cart = inject(CartService);

  constructor() {
    // The cart badge follows whoever is signed in (a guest cart lives in this browser) ...
    effect(() => {
      this.auth.user()?.email;
      untracked(() => this.cart.refreshCount());
    });
    // ... and is re-read where an order may just have emptied it (the server clears the cart once paid).
    this.router.events
      .pipe(
        filter((event): event is NavigationEnd => event instanceof NavigationEnd),
        filter((event) => /^\/(checkout|payment|orders)/.test(event.urlAfterRedirects)),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.cart.refreshCount());
  }

  ngOnInit(): void {
    // The menu is an enhancement: if the catalog is unreachable the rest of the shell still works.
    this.taxonomy.categories().subscribe({
      next: (categories) => this.categories.set(categories.filter((category) => category.active)),
      error: () => this.categories.set([]),
    });
  }

  closeMenus(): void {
    this.menuOpen.set(false);
    this.catalogOpen.set(false);
  }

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
