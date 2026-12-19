import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ShellComponent } from './core/layout/shell.component';

@Component({
  imports: [RouterOutlet, ShellComponent],
  selector: 'app-root',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '<app-shell><router-outlet /></app-shell>',
})
export class App {}
