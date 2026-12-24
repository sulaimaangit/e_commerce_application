import { Routes } from '@angular/router';
export const NOTIFICATION_ROUTES: Routes = [
  {
    path: '', title: 'Notifications',
    loadComponent: () =>
      import('./notifications-page.component').then((m) => m.NotificationsPageComponent),
  },
];
