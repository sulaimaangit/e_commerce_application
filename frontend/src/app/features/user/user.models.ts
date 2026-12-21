export interface UserProfile {
  id: number;
  name: string;
  email: string;
  role: string;
  phone: string | null;
  avatarUrl: string | null;
  provider: 'LOCAL' | 'GOOGLE';
  /** False for Google-only accounts, which can set a password but have none to confirm with. */
  hasPassword: boolean;
  googleLinked: boolean;
  createdAt: string;
  lastLoginAt: string | null;
  version: number;
  /** Whether the owner has confirmed they control the address (needed to place orders). */
  emailVerified: boolean;
}

export interface ProfileUpdate {
  name: string;
  phone: string | null;
  avatarUrl: string | null;
  version: number;
}

export interface SavedAddress {
  id: number;
  label: string;
  recipientName: string;
  phone: string;
  line1: string;
  line2: string | null;
  landmark: string | null;
  city: string;
  state: string;
  pincode: string;
  isDefault: boolean;
  createdAt: string;
  updatedAt: string;
}

export type AddressInput = Omit<SavedAddress, 'id' | 'createdAt' | 'updatedAt' | 'isDefault'> & { isDefault?: boolean };

export const MAX_ADDRESSES = 10;

export interface AdminUserSummary {
  id: number;
  name: string;
  email: string;
  phone: string | null;
  role: string;
  status: 'ACTIVE' | 'DEACTIVATED';
  provider: 'LOCAL' | 'GOOGLE';
  createdAt: string;
  lastLoginAt: string | null;
}

export interface AdminUserPage {
  content: AdminUserSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AdminUserDetail {
  profile: UserProfile;
  status: 'ACTIVE' | 'DEACTIVATED';
  deactivatedAt: string | null;
  addresses: SavedAddress[];
  audit: { action: string; actorEmail: string; details: string | null; at: string }[];
}

export interface AdminUserQuery {
  q?: string;
  role?: string;
  status?: string;
  provider?: string;
  page?: number;
}

/** @deprecated the old unpaged list; the admin pages use {@link AdminUserPage}. */
export interface UserSummary {
  id: number;
  name: string;
  email: string;
  role: string;
  createdAt: string;
}
