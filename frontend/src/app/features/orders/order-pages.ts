import { CurrencyPipe, DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Order } from '../../core/models/api.models';
import { OrderService } from './order.service';

@Component({
  selector: 'app-orders-page', imports: [CurrencyPipe, DatePipe, RouterLink], changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page"><span class="eyebrow">Your account</span><h1>Your orders</h1>
    @if (loading()) { <p>Loading your orders…</p> }
    @else if (error()) { <p class="error-text">{{ error() }}</p> }
    @else if (!orders().length) { <div class="notice"><p>No orders just yet.</p><a class="button" routerLink="/catalog">Find something useful</a></div> }
    @else { @for (order of orders(); track order.id) { <a class="order surface" [routerLink]="['/orders', order.id]"><div><strong>Order #{{ order.id }}</strong><span>{{ order.createdAt | date:'mediumDate' }} · {{ order.status }}</span></div><strong>{{ order.totalAmount | currency:'USD' }}</strong></a> } }
  </section>`,
  styles: [`.page{padding-block:3rem;max-width:54rem}.page h1{font-size:2.7rem;letter-spacing:-.06em}.page>p{color:var(--muted)}.notice{padding:1.2rem;background:white;border-radius:var(--radius);color:var(--muted)}.order{display:flex;justify-content:space-between;align-items:center;margin:.7rem 0;padding:1rem;text-decoration:none}.order span{display:block;color:var(--muted);font-size:.85rem;margin-top:.35rem}`],
})
export class OrdersPageComponent implements OnInit {
  private readonly service = inject(OrderService); readonly orders = signal<Order[]>([]); readonly loading = signal(true); readonly error = signal('');
  ngOnInit(): void { this.service.list().subscribe({ next: page => { this.orders.set(page.content); this.loading.set(false); }, error: error => { this.error.set(error.message); this.loading.set(false); } }); }
}

@Component({
  selector: 'app-order-detail-page', imports: [CurrencyPipe, DatePipe, RouterLink], changeDetection: ChangeDetectionStrategy.OnPush,
  template: `<section class="container page"><a routerLink="/orders">← Your orders</a>
    @if (loading()) { <p>Loading order…</p> }
    @else if (error()) { <p class="error-text">{{ error() }}</p> }
    @else if (order(); as value) { <span class="eyebrow">Order #{{ value.id }}</span><h1>{{ value.status }}</h1><p>Placed {{ value.createdAt | date:'medium' }}</p><div class="surface items">
      @for (item of value.items; track item.productId) { <div><span>{{ item.productName }} × {{ item.quantity }}</span><strong>{{ item.lineTotal | currency:'USD' }}</strong></div> }
      <div class="total"><span>Total</span><strong>{{ value.totalAmount | currency:'USD' }}</strong></div>
    </div> }
  </section>`,
  styles: [`.page{padding-block:3rem;max-width:54rem}.page>a{color:var(--brand);text-decoration:none;font-weight:700}.page h1{font-size:2.7rem;letter-spacing:-.06em;margin:.6rem 0}.page>p{color:var(--muted)}.items{padding:1rem;margin-top:1.5rem}.items div{display:flex;justify-content:space-between;padding:.8rem 0;border-bottom:1px solid var(--line)}.items .total{border:0;font-size:1.1rem}`],
})
export class OrderDetailPageComponent implements OnInit {
  private readonly route = inject(ActivatedRoute); private readonly service = inject(OrderService); readonly order = signal<Order | null>(null); readonly loading = signal(true); readonly error = signal('');
  ngOnInit(): void { this.service.get(Number(this.route.snapshot.paramMap.get('id'))).subscribe({ next: order => { this.order.set(order); this.loading.set(false); }, error: error => { this.error.set(error.message); this.loading.set(false); } }); }
}
