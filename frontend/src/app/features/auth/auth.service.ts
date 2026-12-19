import { Injectable, inject } from '@angular/core';
import { ApiClient } from '../../core/services/api-client.service';
import { AuthResult, LoginPayload, RegisterPayload } from '../../core/models/api.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly api = inject(ApiClient);
  login(payload: LoginPayload) {
    return this.api.post<AuthResult>('/auth/login', payload);
  }
  register(payload: RegisterPayload) {
    return this.api.post<AuthResult>('/auth/register', payload);
  }
  refresh(refreshToken: string) {
    return this.api.post<AuthResult>('/auth/refresh', { refreshToken });
  }
  me() {
    return this.api.get<AuthResult>('/auth/me');
  }
}
