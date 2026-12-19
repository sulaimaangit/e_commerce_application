import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
// TODO(phase-2): gateway forwards notifications but order-service has no notification controller/API.
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly api = inject(ApiClient);
  capabilities() {
    return this.api.get<unknown>('/notifications/capabilities');
  }
}
