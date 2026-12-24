export const PACKAGE_TIER = Object.freeze({
  STARTER: "STARTER",
  PLUS: "PLUS",
  PRO: "PRO",
});

export const WALLET_STATUS = Object.freeze({
  ACTIVE: "ACTIVE",
  FROZEN: "FROZEN",
  CLOSED: "CLOSED",
});

export const PAYMENT_ORDER_STATUS = Object.freeze({
  INITIATED: "INITIATED",
  PENDING: "PENDING",
  SUCCESS: "SUCCESS",
  CANCELED: "CANCELED",
  FAILED: "FAILED",
});

export const WALLET_ENTRY_TYPE = Object.freeze({
  MONTHLY_FREE_GRANT: "MONTHLY_FREE_GRANT",
  MONTHLY_FREE_EXPIRED: "MONTHLY_FREE_EXPIRED",
  RECHARGE_CREDIT: "RECHARGE_CREDIT",
  RESERVE: "RESERVE",
  CAPTURE: "CAPTURE",
  RELEASE: "RELEASE",
  REFUND: "REFUND",
  ADMIN_ADJUSTMENT: "ADMIN_ADJUSTMENT",
});

export const CREDIT_BUCKET = Object.freeze({
  MONTHLY_FREE: "MONTHLY_FREE",
  PURCHASED: "PURCHASED",
});

export const AI_FEATURE_TYPE = Object.freeze({
  RESUME_EXTRACTION: "RESUME_EXTRACTION",
  JOB_EXTRACTION: "JOB_EXTRACTION",
  RESUME_COMPARISON: "RESUME_COMPARISON",
  NONE: "NONE",
});

export const BILLING_REFERENCE_TYPE = Object.freeze({
  PAYMENT_ORDER: "PAYMENT_ORDER",
  MONTHLY_GRANT: "MONTHLY_GRANT",
  AI_TASK: "AI_TASK",
  SYSTEM: "SYSTEM",
});

export const STARTER_PLAN_INFO = Object.freeze({
  id: "starter-free",
  tier: PACKAGE_TIER.STARTER,
  code: "STARTER_FREE",
  name: "Starter Plan",
  description: "50 free credits granted automatically each month.",
  credits: 50,
  bonusCredits: 0,
  totalCredits: 50,
  price: 0,
  currency: "INR",
  popular: false,
  active: true,
  displayOrder: 0,
});
