// Types that mirror the backend DTOs (see docs/API.md).

export type Role = 'ADMIN' | 'AGENT' | 'CUSTOMER';
export type PolicyCategory = 'LIFE' | 'HEALTH' | 'MOTOR';
export type PolicyStatus = 'ACTIVE' | 'LAPSED' | 'CANCELLED' | 'EXPIRED';
export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH';
export type ClaimStatus = 'SUBMITTED' | 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED' | 'SETTLED';
export type ClaimType =
  | 'DEATH'
  | 'HOSPITALIZATION'
  | 'CRITICAL_ILLNESS'
  | 'ACCIDENT'
  | 'MOTOR_DAMAGE'
  | 'MATURITY'
  | 'OTHER';
export type PaymentType = 'PREMIUM' | 'CLAIM_SETTLEMENT';
export type PaymentMethod = 'UPI' | 'NET_BANKING' | 'CARD' | 'CASH' | 'CHEQUE';

export interface User {
  id: number;
  fullName: string;
  email: string;
  role: Role;
  phone?: string;
  dateOfBirth?: string;
  active: boolean;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  user: User;
}

export interface Plan {
  id: number;
  planCode: string;
  name: string;
  category: PolicyCategory;
  description?: string;
  basePremium: number;
  minCoverage: number;
  maxCoverage: number;
  minAge: number;
  maxAge: number;
  minTermYears: number;
  maxTermYears: number;
  active: boolean;
  createdAt?: string;
}

export interface PremiumBreakdown {
  planId: number;
  planCode: string;
  planName: string;
  category: PolicyCategory;
  age: number;
  ageBand: string;
  coverageAmount: number;
  termYears: number;
  riskLevel: RiskLevel;
  basePremium: number;
  ageFactor: number;
  coverageFactor: number;
  termFactor: number;
  riskFactor: number;
  grossPremium: number;
  taxPercent: number;
  taxAmount: number;
  totalPremium: number;
  currency: string;
}

export interface PolicySummary {
  id: number;
  policyNumber: string;
  customerId: number;
  customerName: string;
  planId: number;
  planName: string;
  category: PolicyCategory;
  status: PolicyStatus;
  coverageAmount: number;
  termYears: number;
  riskLevel: RiskLevel;
  annualPremium: number;
  startDate: string;
  endDate: string;
  nextDueDate: string;
  createdAt: string;
}

export interface Nominee {
  id: number;
  policyId: number;
  name: string;
  relationship: string;
  dateOfBirth?: string;
  sharePercent: number;
}

export interface PolicyDetail extends PolicySummary {
  customerEmail: string;
  ageAtIssue: number;
  premiumBreakdown: PremiumBreakdown;
  nominees: Nominee[];
  nomineeTotalShare: number;
  nomineesComplete: boolean;
}

export interface Claim {
  id: number;
  claimNumber: string;
  policyId: number;
  policyNumber: string;
  planName: string;
  category: PolicyCategory;
  customerId: number;
  customerName: string;
  claimType: ClaimType;
  incidentDate: string;
  description: string;
  claimedAmount: number;
  approvedAmount?: number;
  status: ClaimStatus;
  reviewerId?: number;
  reviewerName?: string;
  reviewRemarks?: string;
  submittedAt: string;
  reviewedAt?: string;
  settledAt?: string;
}

export interface Payment {
  id: number;
  receiptReference: string;
  paymentType: PaymentType;
  policyId: number;
  policyNumber: string;
  claimId?: number;
  claimNumber?: string;
  amount: number;
  method: PaymentMethod;
  status: string;
  paymentDate: string;
  notes?: string;
  recordedById: number;
  recordedByName: string;
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface CategoryMix {
  category: PolicyCategory;
  policyCount: number;
  annualisedPremium: number;
}

export interface UpcomingRenewal {
  policyId: number;
  policyNumber: string;
  customerName: string;
  planName: string;
  category: PolicyCategory;
  status: PolicyStatus;
  nextDueDate: string;
  annualPremium: number;
}

export interface DashboardSummary {
  asOfDate: string;
  renewalWindowDays: number;
  totalPolicies: number;
  activePolicies: number;
  lapsedPolicies: number;
  cancelledPolicies: number;
  expiredPolicies: number;
  totalCustomers: number;
  premiumCollected: number;
  claimsSettled: number;
  totalClaims: number;
  pendingClaims: number;
  claimsByStatus: Record<ClaimStatus, number>;
  policyMix: CategoryMix[];
  upcomingRenewals: UpcomingRenewal[];
}

export interface MonthlyPoint {
  month: string;
  premiumCollected: number;
  claimsSettled: number;
}

export interface MonthlyReport {
  months: number;
  fromMonth: string;
  toMonth: string;
  points: MonthlyPoint[];
  totalPremiumCollected: number;
  totalClaimsSettled: number;
}

export interface ClaimsReport {
  totalClaims: number;
  claimsByStatus: Record<ClaimStatus, number>;
  totalClaimedAmount: number;
  totalApprovedAmount: number;
  totalSettledAmount: number;
  claimsRatioPercent: number;
  decidedClaims: number;
  approvedOrSettledClaims: number;
  rejectedClaims: number;
  approvalRatePercent: number;
}

export interface PolicyMixReport {
  totalPolicies: number;
  annualisedPremium: number;
  mix: CategoryMix[];
}

export interface AuditLogEntry {
  id: number;
  actorId?: number;
  actorName?: string;
  actorEmail?: string;
  action: string;
  entityType: string;
  entityId?: number;
  details?: string;
  createdAt: string;
}
