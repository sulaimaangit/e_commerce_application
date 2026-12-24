import { CurrencyPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { loadStripe } from '@stripe/stripe-js/pure';
import type { Stripe, StripeElements, StripePaymentElement } from '@stripe/stripe-js';
import { PaymentService } from './payment.service';

type Mode = 'loading' | 'stripe' | 'stub' | 'unavailable';

/**
 * Collects the payment for one order. With Stripe it shows the Payment Element (card details go straight from
 * the browser to Stripe, never to our backend); with the test stub it offers a "simulate payment" button.
 * Either way the order is only confirmed by the backend (Stripe's signed webhook, or the stub endpoint), so
 * `paid` just means "the provider accepted it, now wait for the order to update".
 */
@Component({
  selector: 'app-pay-now',
  imports: [CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="surface pay" aria-labelledby="pay-title">
      <h2 id="pay-title">Pay {{ amount() | currency: 'INR' }}</h2>
      @switch (mode()) {
        @case ('loading') {
          <p class="muted">Loading the secure payment form…</p>
        }
        @case ('stub') {
          <p class="muted">
            Test mode: no payment provider is configured, so no money changes hands. Use the button
            to mark this order as paid.
          </p>
        }
        @case ('unavailable') {
          <p class="error-text" role="alert">
            {{ error() || 'Online payment is not available right now.' }}
          </p>
          <button class="button button-secondary" type="button" (click)="start()">Try again</button>
        }
      }
      <!-- always rendered so Stripe has somewhere to mount; hidden until it is in use -->
      <div #stripeHost class="stripe-host" [hidden]="mode() !== 'stripe'"></div>
      @if (mode() === 'stripe' || mode() === 'stub') {
        @if (error()) {
          <p class="error-text" role="alert">{{ error() }}</p>
        }
        <button
          class="button"
          type="button"
          [disabled]="submitting() || (mode() === 'stripe' && !ready())"
          (click)="pay()"
        >
          {{
            submitting()
              ? 'Processing…'
              : mode() === 'stub'
                ? 'Simulate successful payment'
                : 'Pay now'
          }}
        </button>
        @if (mode() === 'stripe') {
          <p class="muted small">
            Payments are processed by Stripe. Test card: 4242 4242 4242 4242.
          </p>
        }
      }
    </section>
  `,
  styles: `
    .pay {
      display: grid;
      gap: 0.9rem;
      max-width: 32rem;
      margin-block: 1.2rem;
      padding: 1.2rem;
    }
    h2 {
      margin: 0;
      font-size: 1.3rem;
    }
    .muted {
      color: var(--muted);
      margin: 0;
    }
    .small {
      font-size: 0.85rem;
    }
    .stripe-host {
      min-height: 2rem;
    }
    .stripe-host[hidden] {
      display: none;
    }
  `,
})
export class PayNowComponent implements OnInit {
  readonly orderId = input.required<number>();
  readonly clientSecret = input.required<string>();
  readonly amount = input.required<number>();
  /** The provider accepted the payment; the order itself updates a moment later. */
  readonly paid = output<void>();

  private readonly payments = inject(PaymentService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = viewChild.required<ElementRef<HTMLElement>>('stripeHost');

  readonly mode = signal<Mode>('loading');
  readonly ready = signal(false);
  readonly submitting = signal(false);
  readonly error = signal('');

  private stripe: Stripe | null = null;
  private elements: StripeElements | null = null;
  private element: StripePaymentElement | null = null;

  constructor() {
    this.destroyRef.onDestroy(() => this.element?.destroy());
  }

  ngOnInit(): void {
    this.start();
  }

  start(): void {
    this.mode.set('loading');
    this.error.set('');
    this.payments.config().subscribe({
      next: (config) => {
        if (config.provider === 'stub') {
          this.mode.set('stub');
        } else if (config.provider === 'stripe' && config.publishableKey) {
          void this.mountStripe(config.publishableKey);
        } else {
          this.mode.set('unavailable');
        }
      },
      error: () => {
        this.error.set('We could not load the payment form. Check your connection and try again.');
        this.mode.set('unavailable');
      },
    });
  }

  private async mountStripe(publishableKey: string): Promise<void> {
    try {
      this.stripe ??= await loadStripe(publishableKey);
    } catch {
      this.stripe = null;
    }
    if (!this.stripe) {
      this.error.set(
        'The secure payment form could not be loaded. Disable any blocker for stripe.com and retry.',
      );
      this.mode.set('unavailable');
      return;
    }
    this.element?.destroy();
    this.ready.set(false);
    this.elements = this.stripe.elements({
      clientSecret: this.clientSecret(),
      locale: 'en',
      appearance: {
        theme: 'stripe',
        variables: { colorPrimary: 'var(--brand)', colorDanger: 'var(--danger)', borderRadius: '10px' },
      },
    });
    this.element = this.elements.create('payment', { layout: 'tabs' });
    this.element.on('ready', () => this.ready.set(true));
    this.element.on('loaderror', () => {
      this.error.set(
        'This payment can no longer be completed. Reload the page to see the latest status.',
      );
      this.mode.set('unavailable');
    });
    this.mode.set('stripe');
    this.element.mount(this.host().nativeElement);
  }

  pay(): void {
    if (this.submitting()) return;
    this.error.set('');
    this.submitting.set(true);
    if (this.mode() === 'stub') {
      this.payments.simulateSuccess(this.orderId()).subscribe({
        next: () => {
          this.submitting.set(false);
          this.paid.emit();
        },
        error: (error: { message?: string }) => {
          this.submitting.set(false);
          this.error.set(error.message || 'The test payment could not be completed.');
        },
      });
      return;
    }
    void this.confirmWithStripe();
  }

  private async confirmWithStripe(): Promise<void> {
    if (!this.stripe || !this.elements) return;
    try {
      const { error, paymentIntent } = await this.stripe.confirmPayment({
        elements: this.elements,
        // only used by payment methods that leave the page (bank redirects); cards finish here
        confirmParams: { return_url: `${location.origin}/payment/result/${this.orderId()}` },
        redirect: 'if_required',
      });
      if (error) {
        // card and validation errors carry a message written for the customer
        this.error.set(
          error.type === 'card_error' || error.type === 'validation_error'
            ? error.message || 'Your payment was declined.'
            : 'Something went wrong while processing the payment. Please try again.',
        );
      } else if (
        paymentIntent &&
        (paymentIntent.status === 'succeeded' || paymentIntent.status === 'processing')
      ) {
        this.paid.emit();
      } else {
        this.error.set('The payment was not completed. Please try again.');
      }
    } catch {
      this.error.set('Something went wrong while processing the payment. Please try again.');
    } finally {
      this.submitting.set(false);
    }
  }
}
