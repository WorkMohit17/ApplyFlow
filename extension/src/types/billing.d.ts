export type PackageTier = "STARTER" | "PLUS" | "PRO";

export type WalletStatus = "ACTIVE" | "FROZEN" | "CLOSED";

export type PaymentOrderStatus =
  | "INITIATED"
  | "PENDING"
  | "SUCCESS"
  | "CANCELED"
  | "FAILED";

export type WalletEntryType =
  | "MONTHLY_FREE_GRANT"
  | "MONTHLY_FREE_EXPIRED"
  | "RECHARGE_CREDIT"
  | "RESERVE"
  | "CAPTURE"
  | "RELEASE"
  | "REFUND"
  | "ADMIN_ADJUSTMENT";

export type CreditBucket = "MONTHLY_FREE" | "PURCHASED";

export type AiFeatureType =
  | "RESUME_EXTRACTION"
  | "JOB_EXTRACTION"
  | "RESUME_COMPARISON"
  | "NONE";

export type BillingReferenceType =
  | "PAYMENT_ORDER"
  | "MONTHLY_GRANT"
  | "AI_TASK"
  | "SYSTEM";

export interface APIErrorPayload {
  status: string;
  message: string;
  subErrors?: string[] | null;
}

export interface APIResponse<T> {
  timeStamp: string;
  data?: T;
  error?: APIErrorPayload;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface RechargePackage {
  id: number;
  tier: PackageTier;
  code: string;
  name: string;
  description: string;
  credits: number;
  bonusCredits: number;
  totalCredits: number;
  price: number;
  currency: string;
  popular: boolean;
  active: boolean;
  displayOrder: number;
}

export interface WalletBalance {
  monthlyFreeCredits: number;
  purchasedCredits: number;
  totalAvailableCredits: number;
  reservedCredits: number;
  status: WalletStatus;
  lastFreeGrantPeriod: string | null;
}

export interface WalletTransaction {
  id: number;
  entryType: WalletEntryType;
  creditBucket: CreditBucket;
  featureType: AiFeatureType;
  amount: number;
  freeBalanceAfter: number;
  purchasedBalanceAfter: number;
  reservedBalanceAfter: number;
  referenceType: BillingReferenceType;
  referenceId: number | null;
  description: string;
  createdAt: string;
}

export interface CreatePaymentOrderRequest {
  packageCode?: string;
  packageId?: number;
}

export interface CreatePaymentOrderResponse {
  orderId: number;
  razorpayOrderId: string;
  amountInSubunits: number;
  currency: string;
  keyId: string;
  packageName: string;
  creditsToGrant: number;
}

export interface VerifyPaymentRequest {
  razorpayOrderId: string;
  razorpayPaymentId: string;
  razorpaySignature: string;
}

export interface PaymentOrder {
  id: number;
  receiptId: string;
  razorpayOrderId: string;
  razorpayPaymentId: string | null;
  packageId: number;
  packageTier: PackageTier;
  packageName: string;
  creditsToGrant: number;
  creditsIssued: boolean;
  amount: number;
  currency: string;
  status: PaymentOrderStatus;
  failureReason: string | null;
  capturedAt: string | null;
  createdAt: string;
  updatedAt: string;
}
