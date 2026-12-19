import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { UserSummary } from './user.models';
// TODO(phase-2): profile editing and address endpoints are absent from auth-service.
@Injectable({ providedIn: 'root' })
export class UserService {
  private readonly api = inject(ApiClient);
  currentUser() {
    return this.api.get<unknown>('/auth/me');
  }
  listUsers(page = 0, size = 25) {
    return this.api.get<UserSummary[]>('/auth/users', { page, size });
  }
}
