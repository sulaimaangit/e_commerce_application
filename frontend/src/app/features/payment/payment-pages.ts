import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Payment } from '../../core/models/api.models';
import { PaymentService } from './payment.service';

@Component({ selector: 'app-payment-page', changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page"><span class="eyebrow">Payment</span><h1>Payment details</h1><p>Payment intents are created by the backend after inventory is reserved. Open an order to review its current payment status.</p></section>`,
  styles: [`.page{padding-block:4rem;max-width:48rem}.page h1{font-size:2.7rem;letter-spacing:-.06em}.page p{color:var(--muted);line-height:1.7}`],
}) export class PaymentPageComponent {}

@Component({ selector: 'app-payment-result-page', imports: [CurrencyPipe, DatePipe, RouterLink], changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page"><a routerLink="/orders">← Your orders</a><span class="eyebrow">Payment status</span><h1>Payment update</h1>
    @if (loading()) { <p>Checking payment…</p> } @else if (error()) { <p class="error-text">{{ error() }}</p> } @else if (payment(); as value) {
      <div class="surface payment"><strong>{{ value.status }}</strong><span>{{ value.amount | currency:value.currency }}</span><small>Updated {{ value.createdAt | date:'medium' }}</small></div>
    }
  </section>`,
  styles: [`.page{padding-block:4rem;max-width:48rem}.page>a{display:block;color:var(--brand);text-decoration:none;font-weight:700;margin-bottom:1rem}.page h1{font-size:2.7rem;letter-spacing:-.06em}.page p{color:var(--muted)}.payment{display:grid;gap:.6rem;padding:1.2rem;margin-top:1.5rem}.payment strong{font-size:1.2rem}.payment small{color:var(--muted)}`],
}) export class PaymentResultPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute); private readonly service = inject(PaymentService);
  readonly payment = signal<Payment | null>(null); readonly loading = signal(true); readonly error = signal('');
  ngOnInit(): void { this.service.getForOrder(Number(this.route.snapshot.paramMap.get('orderId'))).subscribe({ next: value => { this.payment.set(value); this.loading.set(false); }, error: error => { this.error.set(error.message); this.loading.set(false); } }); }
}
