import { apiClient } from '../lib/apiClient';
import type { AuthResponse, Role } from './authService';

export interface BusinessDto {
  id: string;
  name: string;
  currencyCode: string;
  taxRatePercent: number;
  invoicePrefix: string;
  address: string | null;
  phone: string | null;
  email: string | null;
  callerRole: Role;
  createdAt: string;
}

export interface BusinessOnboardingResponse {
  business: BusinessDto;
  auth: AuthResponse;
}

export interface CreateBusinessPayload {
  name: string;
  currencyCode?: string;
  taxRatePercent?: number;
  invoicePrefix?: string;
  address?: string;
  phone?: string;
  email?: string;
}

export interface BusinessMemberDto {
  membershipId: string;
  userId: string;
  fullName: string;
  email: string;
  role: Role;
  active: boolean;
  joinedAt: string;
}

export async function createBusiness(
  payload: CreateBusinessPayload,
): Promise<BusinessOnboardingResponse> {
  const response = await apiClient.post<BusinessOnboardingResponse>('/businesses', payload);
  return response.data;
}

export async function listMyBusinesses(): Promise<BusinessDto[]> {
  const response = await apiClient.get<BusinessDto[]>('/businesses');
  return response.data;
}

export async function getBusinessById(businessId: string): Promise<BusinessDto> {
  const response = await apiClient.get<BusinessDto>(`/businesses/${businessId}`);
  return response.data;
}

export async function listBusinessMembers(businessId: string): Promise<BusinessMemberDto[]> {
  const response = await apiClient.get<BusinessMemberDto[]>(`/businesses/${businessId}/members`);
  return response.data;
}

export async function addBusinessMember(
  businessId: string,
  payload: { email: string; role: Role },
): Promise<BusinessMemberDto> {
  const response = await apiClient.post<BusinessMemberDto>(
    `/businesses/${businessId}/members`,
    payload,
  );
  return response.data;
}

export async function updateBusinessMemberRole(
  businessId: string,
  membershipId: string,
  role: Role,
): Promise<BusinessMemberDto> {
  const response = await apiClient.patch<BusinessMemberDto>(
    `/businesses/${businessId}/members/${membershipId}/role`,
    { role },
  );
  return response.data;
}
