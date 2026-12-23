import { api } from './client';
import type {
  AuditLogEntry,
  AuthResponse,
  CategoryMix,
  Claim,
  ClaimType,
  ClaimsReport,
  DashboardSummary,
  MonthlyReport,
  Nominee,
  PageResponse,
  Payment,
  PaymentMethod,
  PaymentType,
  Plan,
  PolicyCategory,
  PolicyDetail,
  PolicyStatus,
  PolicySummary,
  PolicyMixReport,
  PremiumBreakdown,
  RiskLevel,
  User,
} from './types';

// ---------------------------------------------------------------- auth

export async function loginRequest(email: string, password: string): Promise<AuthResponse> {
  const { data } = await api.post<AuthResponse>('/auth/login', { email, password });
  return data;
}

export interface RegisterPayload {
  fullName: string;
  email: string;
  password: string;
  phone?: string;
  dateOfBirth?: string;
}

export async function registerRequest(payload: RegisterPayload): Promise<AuthResponse> {
  const { data } = await api.post<AuthResponse>('/auth/register', payload);
  return data;
}

export async function meRequest(): Promise<User> {
  const { data } = await api.get<User>('/auth/me');
  return data;
}

// --------------------------------------------------------------- plans

export async function fetchPlans(): Promise<Plan[]> {
  const { data } = await api.get<Plan[]>('/plans');
  return data;
}

// ------------------------------------------------------------- premium

export interface QuotePayload {
  planId: number;
  age: number;
  coverageAmount: number;
  termYears: number;
  riskLevel: RiskLevel;
}

export async function quotePremium(payload: QuotePayload): Promise<PremiumBreakdown> {
  const { data } = await api.post<PremiumBreakdown>('/premium/quote', payload);
  return data;
}

// ------------------------------------------------------------ policies

export interface PolicyQuery {
  page?: number;
  size?: number;
  sort?: string;
  status?: PolicyStatus | '';
  category?: PolicyCategory | '';
  search?: string;
  customerId?: number;
}

export interface CreatePolicyPayload {
  planId: number;
  coverageAmount: number;
  termYears: number;
  riskLevel: RiskLevel;
}

export async function fetchPolicies(query: PolicyQuery = {}): Promise<PageResponse<PolicySummary>> {
  const params: Record<string, string | number> = {};
  if (query.page !== undefined) params.page = query.page;
  if (query.size !== undefined) params.size = query.size;
  if (query.sort) params.sort = query.sort;
  if (query.status) params.status = query.status;
  if (query.category) params.category = query.category;
  if (query.search) params.search = query.search;
  if (query.customerId) params.customerId = query.customerId;
  const { data } = await api.get<PageResponse<PolicySummary>>('/policies', { params });
  return data;
}

export async function createPolicy(payload: CreatePolicyPayload): Promise<PolicyDetail> {
  const { data } = await api.post<PolicyDetail>('/policies', payload);
  return data;
}

export async function fetchPolicy(id: number | string): Promise<PolicyDetail> {
  const { data } = await api.get<PolicyDetail>(`/policies/${id}`);
  return data;
}

export async function updatePolicyStatus(id: number, status: PolicyStatus): Promise<PolicyDetail> {
  const { data } = await api.patch<PolicyDetail>(`/policies/${id}/status`, { status });
  return data;
}

export async function fetchPolicyClaims(id: number): Promise<Claim[]> {
  const { data } = await api.get<Claim[]>(`/policies/${id}/claims`);
  return data;
}

// ------------------------------------------------------------ nominees

export interface NomineePayload {
  name: string;
  relationship: string;
  dateOfBirth?: string;
  sharePercent: number;
}

export async function addNominee(policyId: number, payload: NomineePayload): Promise<Nominee> {
  const { data } = await api.post<Nominee>(`/policies/${policyId}/nominees`, payload);
  return data;
}

export async function updateNominee(policyId: number, nomineeId: number, payload: NomineePayload): Promise<Nominee> {
  const { data } = await api.put<Nominee>(`/policies/${policyId}/nominees/${nomineeId}`, payload);
  return data;
}

export async function removeNominee(policyId: number, nomineeId: number): Promise<void> {
  await api.delete(`/policies/${policyId}/nominees/${nomineeId}`);
}

// -------------------------------------------------------------- claims

export interface ClaimQuery {
  page?: number;
  size?: number;
  sort?: string;
  status?: string;
  policyId?: number;
}

export interface SubmitClaimPayload {
  policyId: number;
  claimType: ClaimType;
  incidentDate: string;
  description: string;
  claimedAmount: number;
}

export async function fetchClaims(query: ClaimQuery = {}): Promise<PageResponse<Claim>> {
  const params: Record<string, string | number> = {};
  if (query.page !== undefined) params.page = query.page;
  if (query.size !== undefined) params.size = query.size;
  if (query.sort) params.sort = query.sort;
  if (query.status) params.status = query.status;
  if (query.policyId) params.policyId = query.policyId;
  const { data } = await api.get<PageResponse<Claim>>('/claims', { params });
  return data;
}

export async function submitClaim(payload: SubmitClaimPayload): Promise<Claim> {
  const { data } = await api.post<Claim>('/claims', payload);
  return data;
}

export async function reviewClaim(
  id: number,
  payload: { status: 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED'; approvedAmount?: number; remarks?: string },
): Promise<Claim> {
  const { data } = await api.patch<Claim>(`/claims/${id}/status`, payload);
  return data;
}

// ------------------------------------------------------------ payments

export interface PaymentQuery {
  page?: number;
  size?: number;
  sort?: string;
  type?: PaymentType | '';
  policyId?: number;
}

export interface RecordPaymentPayload {
  paymentType: PaymentType;
  policyId: number;
  claimId?: number;
  amount: number;
  method: PaymentMethod;
  notes?: string;
}

export async function fetchPayments(query: PaymentQuery = {}): Promise<PageResponse<Payment>> {
  const params: Record<string, string | number> = {};
  if (query.page !== undefined) params.page = query.page;
  if (query.size !== undefined) params.size = query.size;
  if (query.sort) params.sort = query.sort;
  if (query.type) params.type = query.type;
  if (query.policyId) params.policyId = query.policyId;
  const { data } = await api.get<PageResponse<Payment>>('/payments', { params });
  return data;
}

export async function recordPayment(payload: RecordPaymentPayload): Promise<Payment> {
  const { data } = await api.post<Payment>('/payments', payload);
  return data;
}

// ------------------------------------------------- dashboard & reports

export async function fetchDashboard(): Promise<DashboardSummary> {
  const { data } = await api.get<DashboardSummary>('/dashboard/summary');
  return data;
}

export async function fetchMonthlyReport(months: number): Promise<MonthlyReport> {
  const { data } = await api.get<MonthlyReport>('/reports/monthly', { params: { months } });
  return data;
}

export async function fetchClaimsReport(): Promise<ClaimsReport> {
  const { data } = await api.get<ClaimsReport>('/reports/claims');
  return data;
}

export async function fetchPolicyMixReport(): Promise<PolicyMixReport> {
  const { data } = await api.get<PolicyMixReport>('/reports/policy-mix');
  return data;
}

export async function fetchCategoryMix(): Promise<CategoryMix[]> {
  const report = await fetchPolicyMixReport();
  return report.mix;
}

// ----------------------------------------------------------- audit logs

export async function fetchAuditLogs(page: number, size: number): Promise<PageResponse<AuditLogEntry>> {
  const { data } = await api.get<PageResponse<AuditLogEntry>>('/audit-logs', { params: { page, size } });
  return data;
}
