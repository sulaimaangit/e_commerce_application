import { DOCUMENT, Injectable, inject } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRouteSnapshot, RouterStateSnapshot, TitleStrategy } from '@angular/router';

export const SITE_NAME = 'RigForge';
export const DEFAULT_TITLE = 'RigForge — PC components, peripherals and gaming gear in India';
export const DEFAULT_DESCRIPTION =
  'Shop processors, graphics cards, motherboards, RAM, storage, monitors and peripherals at RigForge. ' +
  'Genuine PC components with prices in INR, delivered across India.';

/** Sets the tab title, description and social tags; pages with live data (a product) call it themselves. */
@Injectable({ providedIn: 'root' })
export class SeoService {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly document = inject(DOCUMENT);

  set(pageTitle: string | null | undefined, description?: string | null, options: { noindex?: boolean } = {}): void {
    const full = pageTitle ? `${pageTitle} | ${SITE_NAME}` : DEFAULT_TITLE;
    const text = (description || DEFAULT_DESCRIPTION).replace(/\s+/g, ' ').trim().slice(0, 160);
    this.title.setTitle(full);
    this.meta.updateTag({ name: 'description', content: text });
    this.meta.updateTag({ property: 'og:title', content: full });
    this.meta.updateTag({ property: 'og:description', content: text });
    this.meta.updateTag({ property: 'og:url', content: this.document.location?.href ?? '' });
    this.meta.updateTag({ name: 'robots', content: options.noindex ? 'noindex' : 'index,follow' });
  }
}

/**
 * Route `title` plus optional `data.description` / `data.noindex` become the page's head tags. Routes whose
 * page sets its own (data.seo === 'page') are skipped so the page's values are not overwritten.
 */
@Injectable({ providedIn: 'root' })
export class SeoTitleStrategy extends TitleStrategy {
  private readonly seo = inject(SeoService);

  override updateTitle(snapshot: RouterStateSnapshot): void {
    let route: ActivatedRouteSnapshot | null = snapshot.root;
    let data: Record<string, unknown> = {};
    while (route) {
      data = { ...data, ...route.data };
      route = route.firstChild;
    }
    if (data['seo'] === 'page') return;
    this.seo.set(this.buildTitle(snapshot), data['description'] as string | undefined, {
      noindex: data['noindex'] === true,
    });
  }
}
