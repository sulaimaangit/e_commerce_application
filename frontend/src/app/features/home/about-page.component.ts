import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
@Component({
  selector: 'app-about-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container about">
    <span class="eyebrow">Our point of view</span>
    <h1>Fewer things.<br /><em>More meaning.</em></h1>
    <p>
      Field & Form is a small collection of useful objects chosen for their quiet quality, everyday
      usefulness, and ability to feel at home wherever life happens.
    </p>
    <a class="button" routerLink="/catalog">Explore the collection</a>
  </section>`,
  styles: [
    `
      .about {
        padding-block: 5rem;
        max-width: 56rem;
      }
      .about h1 {
        font-size: clamp(3rem, 11vw, 5.5rem);
        line-height: 0.98;
        letter-spacing: -0.07em;
      }
      .about h1 em {
        font-family: Georgia, serif;
        font-weight: 400;
        color: var(--brand);
      }
      .about p {
        max-width: 38rem;
        color: var(--muted);
        font-size: 1.05rem;
        line-height: 1.8;
        margin: 1.5rem 0;
      }
    `,
  ],
})
export class AboutPageComponent {}
