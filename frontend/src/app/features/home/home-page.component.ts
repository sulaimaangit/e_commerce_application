import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Product } from '../../core/models/api.models';
import { ProductService } from '../catalog/product.service';
import { ProductCardComponent } from '../../shared/product-card.component';

@Component({
  selector: 'app-home-page',
  imports: [RouterLink, ProductCardComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="hero">
      <div class="container hero-grid">
        <div class="hero-copy">
          <span class="eyebrow">Good things, made useful</span>
          <h1>Make room for<br /><em>the everyday.</em></h1>
          <p>
            Thoughtful pieces for slower mornings, better meals, and all the little moments in
            between.
          </p>
          <a class="button" routerLink="/catalog"
            >Explore the collection <span aria-hidden="true">→</span></a
          >
          <div class="trust"><span>✳ Thoughtfully sourced</span><span>✳ Made to be used</span></div>
        </div>
        <div class="hero-art" role="img" aria-label="Warmly styled home objects">
          <div class="sun"></div>
          <div class="vase vase-one"></div>
          <div class="vase vase-two"></div>
          <div class="plant">✳</div>
          <div class="art-label">EVERYDAY<br />OBJECTS<br />NO. 01</div>
        </div>
      </div>
    </section>
    <section class="container featured">
      <div class="section-head">
        <div>
          <span class="eyebrow">A few favorites</span>
          <h2>Good things to start with</h2>
        </div>
        <a routerLink="/catalog" class="text-link">Shop everything →</a>
      </div>
      @if (loading()) {
        <div class="grid">
          @for (n of [1, 2, 3, 4]; track n) {
            <div class="skeleton" aria-hidden="true"></div>
          }
        </div>
      } @else if (products().length) {
        <div class="grid">
          @for (product of products(); track product.id; let first = $first) {
            <app-product-card [product]="product" [priority]="first" />
          }
        </div>
      } @else {
        <p class="notice">{{ error() || 'Our shelves are being refreshed. Check back soon.' }}</p>
      }
    </section>
    <section class="promise">
      <div class="container promise-inner">
        <span class="eyebrow">Less, but better</span>
        <h2>Useful things should feel<br />good to live with.</h2>
        <a class="text-link" routerLink="/about">A little about us →</a>
      </div>
    </section>`,
  styles: [
    `
      .hero {
        background: #e9ede4;
      }
      .hero-grid {
        display: grid;
        align-items: center;
        gap: 2rem;
        padding-block: 2.5rem;
      }
      .hero-copy {
        padding-block: 1rem;
      }
      .hero h1 {
        font-size: clamp(2.7rem, 11vw, 5.7rem);
        line-height: 0.98;
        letter-spacing: -0.07em;
        margin: 1rem 0;
      }
      .hero h1 em {
        font-family: Georgia, serif;
        font-weight: 400;
        color: var(--brand);
      }
      .hero-copy p {
        max-width: 28rem;
        color: #515d52;
        line-height: 1.7;
        margin: 1.2rem 0 1.5rem;
      }
      .trust {
        display: flex;
        gap: 1rem;
        flex-wrap: wrap;
        margin-top: 1.5rem;
        color: #4f6255;
        font-size: 0.77rem;
      }
      .hero-art {
        min-height: 19rem;
        position: relative;
        overflow: hidden;
        border-radius: 1.5rem;
        background: linear-gradient(145deg, #d6dfd0, #b5c2ac);
      }
      .sun {
        position: absolute;
        width: 14rem;
        height: 14rem;
        border-radius: 50%;
        background: #e9b879;
        right: 12%;
        top: 8%;
      }
      .vase {
        position: absolute;
        bottom: -1rem;
        background: #f5f0e5;
        box-shadow: inset -1rem 0 1.4rem #c9bfae66;
      }
      .vase-one {
        width: 7rem;
        height: 12rem;
        left: 25%;
        border-radius: 42% 42% 20% 20%;
      }
      .vase-two {
        width: 5rem;
        height: 8rem;
        right: 18%;
        border-radius: 38% 38% 18% 18%;
        background: #9c654b;
      }
      .plant {
        position: absolute;
        top: 19%;
        left: 41%;
        font-size: 5rem;
        color: #375e43;
      }
      .art-label {
        position: absolute;
        bottom: 1rem;
        left: 1rem;
        font-size: 0.62rem;
        letter-spacing: 0.15em;
        line-height: 1.5;
      }
      .featured {
        padding-block: 3rem;
      }
      .section-head {
        display: flex;
        align-items: end;
        justify-content: space-between;
        gap: 1rem;
        margin-bottom: 1.2rem;
      }
      .section-head h2,
      .promise h2 {
        font-size: clamp(1.6rem, 6vw, 2.4rem);
        letter-spacing: -0.05em;
        margin: 0.5rem 0;
      }
      .text-link {
        color: var(--brand);
        font-weight: 700;
        text-decoration: none;
        font-size: 0.9rem;
      }
      .grid {
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 0.8rem;
      }
      .skeleton {
        height: 17rem;
        border-radius: var(--radius);
        background: linear-gradient(100deg, #e9ece6 20%, #f4f5f2 40%, #e9ece6 60%);
        background-size: 200% 100%;
        animation: shimmer 1.4s infinite;
      }
      .notice {
        padding: 2rem;
        background: #fff;
        border-radius: var(--radius);
        color: var(--muted);
      }
      .promise {
        background: #2f5943;
        color: white;
        padding-block: 3.5rem;
      }
      .promise .eyebrow,
      .promise .text-link {
        color: #f1cc91;
      }
      .promise h2 {
        font-family: Georgia, serif;
        font-weight: 400;
        font-size: clamp(2rem, 7vw, 3.5rem);
      }
      @keyframes shimmer {
        to {
          background-position-x: -200%;
        }
      }
      @media (min-width: 700px) {
        .hero-grid {
          grid-template-columns: 1fr 0.9fr;
          padding-block: 4rem;
        }
        .hero-art {
          min-height: 32rem;
        }
        .grid {
          grid-template-columns: repeat(4, minmax(0, 1fr));
          gap: 1rem;
        }
        .featured {
          padding-block: 5rem;
        }
        .skeleton {
          height: 22rem;
        }
      }
    `,
  ],
})
export class HomePageComponent implements OnInit {
  private readonly service = inject(ProductService);
  readonly products = signal<Product[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  ngOnInit(): void {
    this.service.search('', 0, 4).subscribe({
      next: (page) => {
        this.products.set(page.content);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(e.message);
        this.loading.set(false);
      },
    });
  }
}
