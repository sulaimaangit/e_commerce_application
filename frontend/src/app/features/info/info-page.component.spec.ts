import { TestBed } from '@angular/core/testing';
import { Title, Meta } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { TitleStrategy } from '@angular/router';
import { InfoPageComponent } from './info-page.component';
import { INFO_PAGES } from './info-content';
import { DEFAULT_TITLE, SeoTitleStrategy } from '../../core/services/seo.service';

describe('InfoPageComponent and page titles', () => {
  async function open(url: string) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', title: undefined, children: [] },
          { path: 'shipping', title: 'Shipping policy', data: { page: 'shipping', description: 'How orders ship.' }, component: InfoPageComponent },
          { path: 'cart', title: 'Your cart', data: { noindex: true }, children: [] },
        ]),
        { provide: TitleStrategy, useClass: SeoTitleStrategy },
      ],
    });
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl(url);
    return harness;
  }

  it('shows the chosen page, marked as placeholder, with links to the others', async () => {
    const harness = await open('/shipping');
    const el = harness.routeNativeElement as HTMLElement;
    expect(el.querySelector('h1')?.textContent).toBe('Shipping policy');
    expect(el.querySelector('[role=note]')?.textContent).toContain('Placeholder content');
    expect(el.querySelectorAll('section')).toHaveLength(INFO_PAGES['shipping'].sections.length);
    expect([...el.querySelectorAll('.more a')].map((a) => a.getAttribute('href'))).not.toContain('/shipping');
  });

  it('sets the tab title, description and robots tag from the route', async () => {
    await open('/shipping');
    const meta = TestBed.inject(Meta);
    expect(TestBed.inject(Title).getTitle()).toBe('Shipping policy | RigForge');
    expect(meta.getTag('name="description"')?.content).toBe('How orders ship.');
    expect(meta.getTag('name="robots"')?.content).toBe('index,follow');

    await TestBed.inject(Router).navigateByUrl('/cart');
    expect(TestBed.inject(Title).getTitle()).toBe('Your cart | RigForge');
    expect(meta.getTag('name="robots"')?.content).toBe('noindex');

    await TestBed.inject(Router).navigateByUrl('/');
    expect(TestBed.inject(Title).getTitle()).toBe(DEFAULT_TITLE);
  });
});
