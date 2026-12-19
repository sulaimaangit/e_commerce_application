import { ChangeDetectionStrategy, Component, input } from '@angular/core';
@Component({
  selector: 'app-skeleton',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<div class="skeleton" [class.card]="card()" aria-hidden="true"></div>`,
  styles: [
    `
      .skeleton {
        height: 1rem;
        border-radius: 0.45rem;
        background: linear-gradient(100deg, #e9ece6 20%, #f4f5f2 40%, #e9ece6 60%);
        background-size: 200% 100%;
        animation: shine 1.4s infinite;
      }
      .card {
        height: 18rem;
        border-radius: var(--radius);
      }
      @keyframes shine {
        to {
          background-position-x: -200%;
        }
      }
    `,
  ],
})
export class SkeletonComponent {
  readonly card = input(false);
}
