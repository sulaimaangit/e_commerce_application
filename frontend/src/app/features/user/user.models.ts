export interface UserProfile {
  id: number;
  name: string;
  email: string;
}
// TODO(phase-2): profile/address response DTOs do not exist in backend.
export interface UserSummary {
  id: number;
  name: string;
  email: string;
  role: string;
  createdAt: string;
}
