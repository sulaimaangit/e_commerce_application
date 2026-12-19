import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly message = signal('');
  show(message: string): void {
    this.message.set(message);
    globalThis.setTimeout(() => this.message.set(''), 2600);
  }
}
