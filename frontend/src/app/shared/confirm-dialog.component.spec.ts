import { TestBed } from '@angular/core/testing';
import { ConfirmService } from '../core/services/confirm.service';
import { ConfirmDialogComponent } from './confirm-dialog.component';

describe('ConfirmDialogComponent', () => {
  function setup() {
    const fixture = TestBed.createComponent(ConfirmDialogComponent);
    fixture.detectChanges();
    return { fixture, confirm: TestBed.inject(ConfirmService), el: fixture.nativeElement as HTMLElement };
  }
  const buttons = (el: HTMLElement) => [...el.querySelectorAll('button')];

  it('renders nothing until a question is asked', () => {
    const { el } = setup();
    expect(el.querySelector('[role=alertdialog]')).toBeNull();
  });

  it('shows the question and resolves true on confirm', async () => {
    const { fixture, confirm, el } = setup();
    const answer = confirm.ask({ title: 'Delete it?', message: 'Gone for good.', confirmLabel: 'Delete', danger: true });
    fixture.detectChanges();
    expect(el.querySelector('[role=alertdialog]')?.textContent).toContain('Delete it?');
    expect(el.textContent).toContain('Gone for good.');
    buttons(el).find((b) => b.textContent?.includes('Delete'))!.click();
    await expect(answer).resolves.toBe(true);
    fixture.detectChanges();
    expect(el.querySelector('[role=alertdialog]')).toBeNull();
  });

  it('resolves false on cancel, and a second question counts as "no" to the first', async () => {
    const { fixture, confirm, el } = setup();
    const first = confirm.ask({ title: 'One', message: 'm' });
    fixture.detectChanges();
    buttons(el).find((b) => b.textContent?.includes('Cancel'))!.click();
    await expect(first).resolves.toBe(false);

    const a = confirm.ask({ title: 'A', message: 'm' });
    const b = confirm.ask({ title: 'B', message: 'm' });
    await expect(a).resolves.toBe(false);
    confirm.answer(true);
    await expect(b).resolves.toBe(true);
  });
});
