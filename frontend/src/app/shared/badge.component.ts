import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type BadgeTone = 'neutral' | 'info' | 'success' | 'warning' | 'danger';

@Component({
  selector: 'app-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<span class="badge" [class]="tone()"><ng-content /></span>`,
  styles: `
    .badge {
      display: inline-block;
      padding: 0.12rem 0.6rem;
      border-radius: 999px;
      font-size: 0.75rem;
      font-weight: 700;
      white-space: nowrap;
      background: #eceee9;
      color: #3f463f;
    }
    .info { background: #e4eefb; color: #1d4b86; }
    .success { background: #e1f3e8; color: #17603a; }
    .warning { background: #fdf0d5; color: #8a5a00; }
    .danger { background: #fbe4e4; color: #912323; }
  `,
})
export class BadgeComponent {
  readonly tone = input<BadgeTone>('neutral');
}
