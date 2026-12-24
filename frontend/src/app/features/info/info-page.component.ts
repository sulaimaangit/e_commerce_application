import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { INFO_PAGES } from './info-content';

/** One customer-information page; the route's `page` data picks which. */
@Component({
  selector: 'app-info-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (content(); as info) {
      <article class="container info">
        <span class="eyebrow">{{ info.eyebrow }}</span>
        <h1>{{ info.title }}</h1>
        <p class="placeholder-note" role="note">
          <strong>Placeholder content.</strong> This page is a draft. Text in [square brackets] has to be replaced with
          RigForge's real details and reviewed before the store goes live.
        </p>
        <p class="intro">{{ info.intro }}</p>
        @for (section of info.sections; track section.heading) {
          <section>
            <h2>{{ section.heading }}</h2>
            @for (paragraph of section.paragraphs; track $index) {
              <p>{{ paragraph }}</p>
            }
          </section>
        }
        <nav class="more" aria-label="More help">
          @for (link of links; track link.path) {
            @if (link.path !== page()) {
              <a [routerLink]="'/' + link.path">{{ link.label }}</a>
            }
          }
        </nav>
      </article>
    }
  `,
  styles: `
    .info { max-width: 46rem; padding-block: 3rem 4rem; }
    h1 { font-size: clamp(2.2rem, 7vw, 3.4rem); letter-spacing: -0.05em; line-height: 1.05; margin: 0.5rem 0 1.2rem; }
    .placeholder-note { border: 1px dashed var(--accent-ink); background: #fdf4e7; color: #6b4210; border-radius: 0.8rem;
      padding: 0.8rem 1rem; font-size: 0.9rem; line-height: 1.55; }
    .intro { font-size: 1.1rem; color: var(--muted); line-height: 1.7; margin: 1.5rem 0 0.5rem; }
    section { border-top: 1px solid var(--line); padding-top: 1.2rem; margin-top: 1.6rem; }
    h2 { font-size: 1.15rem; margin: 0 0 0.6rem; letter-spacing: -0.02em; }
    section p { line-height: 1.75; color: #3d4740; margin: 0.4rem 0; }
    .more { display: flex; flex-wrap: wrap; gap: 0.5rem 1.2rem; margin-top: 2.5rem; padding-top: 1.2rem; border-top: 1px solid var(--line); }
    .more a { color: var(--brand); font-weight: 650; }
  `,
})
export class InfoPageComponent {
  private readonly route = inject(ActivatedRoute);
  readonly page = toSignal(this.route.data.pipe(map((data) => String(data['page'] ?? ''))), { initialValue: '' });
  readonly content = computed(() => INFO_PAGES[this.page()] ?? null);
  readonly links = INFO_LINKS;
}

export const INFO_LINKS = [
  { path: 'contact', label: 'Contact us' },
  { path: 'shipping', label: 'Shipping' },
  { path: 'returns', label: 'Returns and refunds' },
  { path: 'privacy', label: 'Privacy' },
  { path: 'terms', label: 'Terms' },
];
