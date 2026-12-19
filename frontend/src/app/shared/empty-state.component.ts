import { ChangeDetectionStrategy, Component, input } from '@angular/core';
@Component({
  selector: 'app-empty-state',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="empty">
    <h2>{{ title() }}</h2>
    <p>{{ message() }}</p>
    <ng-content />
  </section>`,
  styles: [
    `
      .empty {
        text-align: center;
        padding: 3rem 1rem;
        color: var(--muted);
      }
      h2 {
        color: var(--ink);
        margin: 0 0 0.5rem;
      }
      p {
        margin: 0 0 1rem;
      }
    `,
  ],
})
export class EmptyStateComponent {
  readonly title = input('Nothing here yet');
  readonly message = input('Check back soon.');
}
