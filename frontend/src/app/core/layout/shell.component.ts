import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthState } from '../services/auth-state.service';
import { ToastService } from '../services/toast.service';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="site-header">
      <div class="container header-row">
        <a class="brand" routerLink="/" aria-label="Field and Form home"
          ><span class="brand-mark">f.</span
          ><span>field<span class="brand-amp">&</span>form</span></a
        >
        <button
          class="menu-toggle"
          type="button"
          (click)="menuOpen.update((v) => !v)"
          [attr.aria-expanded]="menuOpen()"
          aria-label="Toggle navigation"
        >
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M4 12h16M4 17h16" /></svg>
        </button>
        <nav class="main-nav" [class.open]="menuOpen()" aria-label="Main navigation">
          <a routerLink="/catalog" routerLinkActive="active" (click)="menuOpen.set(false)">Shop</a>
          <a routerLink="/about" (click)="menuOpen.set(false)">Our story</a>
          @if (auth.isAuthenticated()) {
            <a routerLink="/cart" (click)="menuOpen.set(false)">Cart</a
            ><a routerLink="/user/profile" (click)="menuOpen.set(false)">Account</a>
            @if (auth.isAdmin()) {
              <a routerLink="/admin" (click)="menuOpen.set(false)">Admin</a>
            }
            <button class="nav-login" type="button" (click)="logout()">Sign out</button>
          } @else {
            <a class="nav-login" routerLink="/auth/login" (click)="menuOpen.set(false)">Sign in</a>
          }
          <a class="bag-link" routerLink="/cart" aria-label="Shopping cart"
            ><svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="M5 8h14l-1 13H6L5 8Zm4 0a3 3 0 0 1 6 0" /></svg
          ></a>
        </nav>
      </div>
    </header>
    <main><ng-content /></main>
    <footer class="site-footer">
      <div class="container footer-row">
        <a class="brand" routerLink="/"
          ><span class="brand-mark">f.</span
          ><span>field<span class="brand-amp">&</span>form</span></a
        >
        <p>Useful things, made for everyday.</p>
        <span>© 2026 Field & Form</span>
      </div>
    </footer>
    @if (toast.message()) {
      <div class="toast" role="status" aria-live="polite">{{ toast.message() }}</div>
    }
  `,
  styles: [
    `
      :host {
        display: block;
        min-height: 100dvh;
      }
      .site-header {
        position: sticky;
        top: 0;
        z-index: 10;
        background: rgba(248, 248, 244, 0.96);
        border-bottom: 1px solid var(--line);
        backdrop-filter: blur(10px);
      }
      .header-row {
        min-height: 4.5rem;
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 1rem;
      }
      .brand {
        display: inline-flex;
        align-items: center;
        gap: 0.55rem;
        font-weight: 800;
        text-decoration: none;
        letter-spacing: -0.04em;
        font-size: 1.13rem;
      }
      .brand-mark {
        display: grid;
        place-items: center;
        width: 2rem;
        height: 2rem;
        border-radius: 50%;
        background: var(--brand);
        color: #fff;
        font-family: Georgia, serif;
        font-size: 1.4rem;
      }
      .brand-amp {
        color: #b27425;
        margin-inline: 0.1rem;
      }
      .main-nav {
        display: none;
        align-items: center;
        gap: 1.35rem;
      }
      .main-nav.open {
        display: flex;
        position: absolute;
        top: 4.5rem;
        left: 0;
        right: 0;
        flex-direction: column;
        align-items: stretch;
        padding: 1rem max(1rem, calc((100vw - 72rem) / 2));
        background: var(--paper);
        border-bottom: 1px solid var(--line);
      }
      .main-nav a,
      .nav-login {
        color: var(--ink);
        text-decoration: none;
        font-weight: 650;
      }
      .main-nav a.active {
        color: var(--brand);
      }
      .nav-login {
        border: 0;
        background: none;
        text-align: left;
        padding: 0;
        cursor: pointer;
      }
      .menu-toggle {
        border: 0;
        background: none;
        padding: 0.5rem;
      }
      .menu-toggle svg,
      .bag-link svg {
        width: 1.4rem;
        height: 1.4rem;
        fill: none;
        stroke: currentColor;
        stroke-width: 1.7;
        stroke-linecap: round;
        stroke-linejoin: round;
      }
      .bag-link {
        display: none;
      }
      .site-footer {
        margin-top: 5rem;
        border-top: 1px solid var(--line);
        padding: 1.5rem 0;
        color: var(--muted);
        font-size: 0.85rem;
      }
      .footer-row {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: 1rem;
        flex-wrap: wrap;
      }
      .footer-row p {
        margin: 0;
      }
      .toast {
        position: fixed;
        z-index: 20;
        bottom: 1rem;
        left: 50%;
        transform: translateX(-50%);
        background: #20251f;
        color: white;
        border-radius: 999px;
        padding: 0.8rem 1.2rem;
        box-shadow: 0 8px 30px #0003;
      }
      @media (min-width: 700px) {
        .menu-toggle {
          display: none;
        }
        .main-nav,
        .main-nav.open {
          position: static;
          display: flex;
          flex-direction: row;
          align-items: center;
          padding: 0;
          background: none;
          border: 0;
        }
        .main-nav a,
        .nav-login {
          font-size: 0.92rem;
        }
        .bag-link {
          display: block;
        }
        .site-footer {
          margin-top: 7rem;
        }
      }
    `,
  ],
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
