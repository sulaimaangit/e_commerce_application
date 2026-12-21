import { Injectable, inject } from '@angular/core';
import { Observable, shareReplay } from 'rxjs';
import { ApiClient } from '../../core/services/api-client.service';
import {
  AddressInput,
  AdminUserDetail,
  AdminUserPage,
  AdminUserQuery,
  AdminUserSummary,
  ProfileUpdate,
  SavedAddress,
  UserProfile,
} from './user.models';

@Injectable({ providedIn: 'root' })
export class UserService {
  private readonly api = inject(ApiClient);
  private states$: Observable<string[]> | null = null;

  // ----- the signed-in user
  profile() {
    return this.api.get<UserProfile>('/users/me');
  }
  updateProfile(input: ProfileUpdate) {
    return this.api.patch<UserProfile>('/users/me', input);
  }
  /**
   * Starts an email change: a confirmation link is sent to the NEW address and nothing changes until it is clicked
   * (the old address keeps working meanwhile).
   */
  changeEmail(newEmail: string, currentPassword: string) {
    return this.api.post<{ message: string }>('/users/me/email', { newEmail, currentPassword });
  }
  /** {@code currentPassword} is omitted for a Google-only account setting its first password. */
  changePassword(newPassword: string, currentPassword?: string) {
    return this.api.post<void>('/users/me/password', { currentPassword, newPassword });
  }
  deactivate(confirmation: { password?: string; confirmEmail?: string }) {
    return this.api.delete<void>('/users/me', confirmation);
  }

  // ----- saved addresses
  addresses() {
    return this.api.get<SavedAddress[]>('/users/me/addresses');
  }
  addAddress(input: AddressInput) {
    return this.api.post<SavedAddress>('/users/me/addresses', input);
  }
  updateAddress(id: number, input: AddressInput) {
    return this.api.put<SavedAddress>(`/users/me/addresses/${id}`, input);
  }
  deleteAddress(id: number) {
    return this.api.delete<void>(`/users/me/addresses/${id}`);
  }
  makeDefault(id: number) {
    return this.api.post<SavedAddress>(`/users/me/addresses/${id}/default`, {});
  }
  /** The fixed list of states and union territories (shared with the server's validation). */
  states() {
    return (this.states$ ??= this.api.get<string[]>('/users/states').pipe(shareReplay({ bufferSize: 1, refCount: false })));
  }

  // ----- administrators
  searchUsers(query: AdminUserQuery, size = 20) {
    return this.api.get<AdminUserPage>('/users', {
      q: query.q?.trim() || undefined,
      role: query.role,
      status: query.status,
      provider: query.provider,
      page: query.page ?? 0,
      size,
    });
  }
  adminUser(id: number) {
    return this.api.get<AdminUserDetail>(`/users/${id}`);
  }
  adminUpdate(id: number, input: { name: string; phone: string | null; version: number }) {
    return this.api.patch<AdminUserDetail>(`/users/${id}`, input);
  }
  activate(id: number) {
    return this.api.post<AdminUserSummary>(`/users/${id}/activate`, {});
  }
  deactivateUser(id: number) {
    return this.api.post<AdminUserSummary>(`/users/${id}/deactivate`, {});
  }
}
