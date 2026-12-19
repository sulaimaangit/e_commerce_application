import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
@Component({
  selector: 'app-admin-layout',
  imports: [RouterLink, RouterOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container admin">
    <aside>
      <span class="eyebrow">Workspace</span>
      <nav aria-label="Admin navigation">
        <a routerLink="/admin">Overview</a><a routerLink="/admin/products">Products</a
        ><a routerLink="/admin/inventory">Inventory</a><a routerLink="/admin/orders">Orders</a
        ><a routerLink="/admin/sales">Sales</a>
      </nav>
    </aside>
    <div class="content"><router-outlet /></div>
  </section>`,
  styles: [
    `
      .admin {
        display: grid;
        gap: 1.5rem;
        padding-block: 2rem;
      }
      .admin aside {
        border-bottom: 1px solid var(--line);
        padding-bottom: 1rem;
      }
      .admin nav {
        display: flex;
        gap: 0.5rem;
        overflow: auto;
        margin-top: 0.6rem;
      }
      .admin nav a {
        white-space: nowrap;
        text-decoration: none;
        padding: 0.55rem 0.75rem;
        border-radius: 999px;
        background: white;
        font-size: 0.85rem;
        font-weight: 650;
      }
      .content {
        min-width: 0;
      }
      @media (min-width: 800px) {
        .admin {
          grid-template-columns: 12rem 1fr;
          gap: 2rem;
          padding-block: 3rem;
        }
        .admin aside {
          border: 0;
        }
        .admin nav {
          flex-direction: column;
          overflow: visible;
        }
        .admin nav a {
          border-radius: 0.6rem;
        }
      }
    `,
  ],
})
export class AdminLayoutComponent {}
