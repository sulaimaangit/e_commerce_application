import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly message = signal('');
  readonly reference = signal('');
  private timeout: ReturnType<typeof setTimeout> | null = null;

  show(message: string): void {
    this.message.set(message);
    this.reference.set('');
    this.scheduleClear();
  }

  showWithReference(message: string, reference: string): void {
    this.message.set(message);
    this.reference.set(reference);
    this.scheduleClear();
  }

  showReference(reference: string): void {
    this.message.set('');
    this.reference.set(reference);
    this.scheduleClear();
  }

  private scheduleClear(): void {
    if (this.timeout !== null) globalThis.clearTimeout(this.timeout);
    this.timeout = globalThis.setTimeout(() => {
      this.message.set('');
      this.reference.set('');
      this.timeout = null;
    }, 5000);
  }
}
