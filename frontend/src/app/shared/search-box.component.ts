import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, computed, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, map, of, switchMap } from 'rxjs';
import { Product } from '../core/models/api.models';
import { ProductService } from '../features/catalog/product.service';

export const SUGGEST_MIN_CHARS = 2;
export const SUGGEST_DEBOUNCE_MS = 200;
const SUGGEST_COUNT = 6;

/**
 * The header search: typing at least two characters suggests matching products (an ARIA combobox), Enter on a
 * suggestion opens it, and Enter otherwise searches the catalog.
 */
@Component({
  selector: 'app-search-box',
  imports: [CurrencyPipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(document:click)': 'outside($event)' },
  template: `
    <form class="search" role="search" (submit)="submit($event)">
      <label class="sr-only" for="site-search">Search products</label>
      <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="m16 16 4.5 4.5" /></svg>
      <input
        #input
        id="site-search"
        type="search"
        name="q"
        placeholder="Search CPUs, GPUs, SSDs, brands…"
        autocomplete="off"
        enterkeyhint="search"
        role="combobox"
        aria-autocomplete="list"
        aria-controls="search-suggestions"
        [attr.aria-expanded]="open()"
        [attr.aria-activedescendant]="active() >= 0 ? 'suggestion-' + active() : null"
        [value]="term()"
        (input)="type(input.value)"
        (focus)="focused.set(true)"
        (keydown)="key($event)"
      />
      <ul id="search-suggestions" role="listbox" aria-label="Product suggestions" [hidden]="!open()">
        @for (item of suggestions(); track item.id; let i = $index) {
          <li
            [id]="'suggestion-' + i"
            role="option"
            [attr.aria-selected]="i === active()"
            [class.active]="i === active()"
            (mousedown)="$event.preventDefault()"
            (click)="choose(item)"
            (mouseenter)="active.set(i)"
          >
            <span class="name">{{ item.name }}</span>
            <span class="meta">{{ item.brand }} · {{ item.price | currency: 'INR' : 'symbol' : '1.0-0' }}</span>
          </li>
        }
        <li class="all" role="option" [id]="'suggestion-' + suggestions().length"
          [attr.aria-selected]="active() === suggestions().length" [class.active]="active() === suggestions().length"
          (mousedown)="$event.preventDefault()" (click)="searchAll()" (mouseenter)="active.set(suggestions().length)">
          See all results for “{{ term().trim() }}”
        </li>
      </ul>
      <span class="sr-only" aria-live="polite">{{ announcement() }}</span>
    </form>
  `,
  styles: `
    :host { display: block; grid-area: search; }
    .search { position: relative; display: flex; align-items: center; }
    svg { position: absolute; left: 0.85rem; color: var(--muted); width: 1.1rem; height: 1.1rem; pointer-events: none;
      fill: none; stroke: currentColor; stroke-width: 2; stroke-linecap: round; }
    input { width: 100%; min-height: 2.7rem; border: 1px solid var(--line); border-radius: 0.7rem; background: var(--paper);
      padding: 0.5rem 0.9rem 0.5rem 2.5rem; color: var(--ink); transition: border-color 0.15s, background 0.15s, box-shadow 0.15s; }
    input:focus { outline: none; background: #fff; border-color: var(--brand); box-shadow: 0 0 0 3px var(--brand-tint); }
    ul { position: absolute; z-index: 40; top: calc(100% + 0.35rem); left: 0; right: 0; margin: 0; padding: 0.35rem;
      list-style: none; background: #fff; border: 1px solid var(--line); border-radius: 0.8rem; box-shadow: var(--shadow-md); }
    ul[hidden] { display: none; }
    li { display: grid; gap: 0.1rem; padding: 0.55rem 0.7rem; border-radius: 0.55rem; cursor: pointer; }
    li.active { background: var(--paper); }
    .name { font-weight: 650; color: var(--ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .meta { font-size: 0.8rem; color: var(--muted); }
    .all { color: var(--brand); font-weight: 700; font-size: 0.88rem; border-top: 1px solid var(--line); border-radius: 0 0 0.55rem 0.55rem; }
    .sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class SearchBoxComponent {
  private readonly products = inject(ProductService);
  private readonly router = inject(Router);
  private readonly host = inject(ElementRef<HTMLElement>);
  /** Emitted after a search or a chosen suggestion, so the header can close its menus. */
  readonly searched = output<void>();
  readonly term = signal('');
  readonly focused = signal(false);
  readonly active = signal(-1);
  readonly suggestions = signal<Product[]>([]);
  readonly open = computed(() => this.focused() && this.term().trim().length >= SUGGEST_MIN_CHARS && this.ready());
  readonly announcement = computed(() => {
    if (!this.open()) return '';
    const count = this.suggestions().length;
    return count ? `${count} ${count === 1 ? 'suggestion' : 'suggestions'} available` : 'No matching products';
  });
  private readonly ready = signal(false);

  constructor() {
    toObservable(this.term)
      .pipe(
        map((term) => term.trim()),
        debounceTime(SUGGEST_DEBOUNCE_MS),
        distinctUntilChanged(),
        switchMap((q) =>
          q.length < SUGGEST_MIN_CHARS
            ? of(null)
            : this.products.list({ q, size: SUGGEST_COUNT }).pipe(
                map((page) => page.content),
                catchError(() => of([] as Product[])),
              ),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((items) => {
        this.suggestions.set(items ?? []);
        this.ready.set(items !== null);
        this.active.set(-1);
      });
  }

  type(value: string): void {
    this.term.set(value);
    this.focused.set(true);
    this.ready.set(false);
  }

  key(event: KeyboardEvent): void {
    const last = this.suggestions().length; // the "see all" row
    if (event.key === 'Escape') {
      if (this.open()) event.stopPropagation();
      this.focused.set(false);
      return;
    }
    if (!this.open()) return;
    if (event.key === 'ArrowDown') {
      event.preventDefault();
      this.active.update((i) => (i >= last ? 0 : i + 1));
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      this.active.update((i) => (i <= 0 ? last : i - 1));
    } else if (event.key === 'Enter' && this.active() >= 0 && this.active() < last) {
      event.preventDefault();
      this.choose(this.suggestions()[this.active()]);
    }
  }

  submit(event: Event): void {
    event.preventDefault();
    this.searchAll();
  }

  searchAll(): void {
    const q = this.term().trim();
    this.done();
    void this.router.navigate(['/catalog'], { queryParams: q ? { q } : {} });
  }

  choose(item: Product): void {
    this.done();
    this.term.set('');
    void this.router.navigate(['/catalog', item.id]);
  }

  outside(event: Event): void {
    if (!this.host.nativeElement.contains(event.target as Node)) this.focused.set(false);
  }

  private done(): void {
    this.focused.set(false);
    this.active.set(-1);
    (this.host.nativeElement.querySelector('input') as HTMLInputElement | null)?.blur();
    this.searched.emit();
  }
}
