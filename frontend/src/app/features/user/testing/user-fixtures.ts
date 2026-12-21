import { AdminUserDetail, AdminUserSummary, SavedAddress, UserProfile } from '../user.models';

export const profile = (over: Partial<UserProfile> = {}): UserProfile => ({
  id: 5,
  name: 'Asha Rao',
  email: 'asha@example.com',
  role: 'ROLE_USER',
  phone: '+919876543210',
  avatarUrl: null,
  provider: 'LOCAL',
  hasPassword: true,
  googleLinked: false,
  createdAt: '2026-01-10T18:40:00Z',
  lastLoginAt: '2026-01-12T05:00:00Z',
  version: 3,
  emailVerified: true,
  ...over,
});

export const googleOnly = (): UserProfile =>
  profile({ provider: 'GOOGLE', hasPassword: false, googleLinked: true, phone: null });

export const address = (id: number, label: string, isDefault = false): SavedAddress => ({
  id,
  label,
  recipientName: 'Asha Rao',
  phone: '+919876543210',
  line1: `${id} MG Road`,
  line2: null,
  landmark: null,
  city: 'Bengaluru',
  state: 'Karnataka',
  pincode: '560038',
  isDefault,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
});

export const adminSummary = (over: Partial<AdminUserSummary> = {}): AdminUserSummary => ({
  id: 5,
  name: 'Asha Rao',
  email: 'asha@example.com',
  phone: '+919876543210',
  role: 'ROLE_USER',
  status: 'ACTIVE',
  provider: 'LOCAL',
  createdAt: '2026-01-10T18:40:00Z',
  lastLoginAt: '2026-01-12T05:00:00Z',
  ...over,
});

export const adminDetail = (over: Partial<AdminUserDetail> = {}): AdminUserDetail => ({
  profile: profile(),
  status: 'ACTIVE',
  deactivatedAt: null,
  addresses: [address(1, 'Home', true)],
  audit: [
    { action: 'ADMIN_PROFILE_UPDATED', actorEmail: 'ops@rigforge.test', details: 'Changed: phone', at: '2026-01-12T05:00:00Z' },
    { action: 'PROFILE_UPDATED', actorEmail: 'asha@example.com', details: 'Changed: name', at: '2026-01-11T05:00:00Z' },
  ],
  ...over,
});

export const STATES = ['Delhi', 'Karnataka', 'Maharashtra', 'West Bengal'];
