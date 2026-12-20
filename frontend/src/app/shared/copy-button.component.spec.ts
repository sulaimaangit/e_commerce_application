import { TestBed } from '@angular/core/testing';
import { CopyButtonComponent } from './copy-button.component';

describe('CopyButtonComponent', () => {
  afterEach(() => vi.useRealTimers());

  function setup() {
    const fixture = TestBed.createComponent(CopyButtonComponent);
    fixture.componentRef.setInput('value', 'RF-000012');
    fixture.componentRef.setInput('label', 'order number');
    fixture.detectChanges();
    return fixture;
  }

  it('copies the value to the clipboard and confirms it', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    const fixture = setup();
    const button = fixture.nativeElement.querySelector('button') as HTMLButtonElement;
    expect(button.getAttribute('aria-label')).toBe('Copy order number');

    button.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(writeText).toHaveBeenCalledWith('RF-000012');
    expect(button.textContent).toContain('Copied');
    expect(fixture.nativeElement.querySelector('[role=status]').textContent).toContain('order number copied');
  });

  it('says so when the clipboard is unavailable', async () => {
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText: vi.fn().mockRejectedValue(new Error('denied')) },
      configurable: true,
    });
    const fixture = setup();
    const button = fixture.nativeElement.querySelector('button') as HTMLButtonElement;

    button.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(button.textContent).toContain('Copy failed');
  });
});
