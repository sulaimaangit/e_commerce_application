import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
@Component({
  selector: 'app-not-found-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container not-found">
    <span class="eyebrow">404 · A little detour</span>
    <h1>This page wandered off.</h1>
    <p>Let’s get you back to the good stuff.</p>
    <a class="button" routerLink="/">Back to home</a>
  </section>`,
  styles: [
    `
      .not-found {
        padding-block: 6rem;
        text-align: center;
      }
      .not-found h1 {
        font-size: clamp(2.4rem, 9vw, 4rem);
        letter-spacing: -0.06em;
        margin: 0.7rem;
      }
      .not-found p {
        color: var(--muted);
        margin-bottom: 1.5rem;
      }
    `,
  ],
})
export class NotFoundPageComponent {}
