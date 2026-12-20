import { Injectable, signal } from '@angular/core';

export interface ConfirmOptions {
  title: string;
  message: string;
  confirmLabel?: string;
  cancelLabel?: string;
  /** Styles the confirm button as destructive. */
  danger?: boolean;
}

/** Asks the user to confirm. One dialog at a time; the shell renders it. Resolves true only on "confirm". */
@Injectable({ providedIn: 'root' })
export class ConfirmService {
  private resolver: ((answer: boolean) => void) | null = null;
  readonly request = signal<ConfirmOptions | null>(null);

  ask(options: ConfirmOptions): Promise<boolean> {
    // a second question while one is open counts as "no" to the first
    this.resolver?.(false);
    this.request.set(options);
    return new Promise<boolean>((resolve) => (this.resolver = resolve));
  }

  answer(confirmed: boolean): void {
    const resolve = this.resolver;
    this.resolver = null;
    this.request.set(null);
    resolve?.(confirmed);
  }
}
