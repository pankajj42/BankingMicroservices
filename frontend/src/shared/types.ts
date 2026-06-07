export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

export interface AuthTokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
}

export interface AccountResponse {
  id: string;
  userId: string;
  availableBalance: string;
  heldBalance: string;
  currency: string;
  status: string;
  createdAt: string;
  updatedAt: string;
  version: number;
}

export type TransactionType =
  | "DEPOSIT"
  | "WITHDRAW"
  | "TRANSFER_INTERNAL"
  | "TRANSFER_EXTERNAL_OUT"
  | "TRANSFER_EXTERNAL_IN";

export type TransactionStatus =
  | "PENDING"
  | "PROCESSING"
  | "PROCESSING_EXTERNAL"
  | "COMPLETED"
  | "FAILED"
  | "EXPIRED";

export interface TransactionResponse {
  id: string;
  idempotencyKey: string;
  accountId: string;
  userId: string;
  type: TransactionType;
  status: TransactionStatus;
  amount: string;
  currency: string;
  description?: string;
  targetAccountId?: string;
  partnerReferenceId?: string;
  metadata?: Record<string, unknown>;
  createdAt: string;
  updatedAt: string;
  version: number;
}

export interface TransactionStatusResponse {
  id: string;
  status: TransactionStatus;
}

export interface SpringPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  size: number;
  number: number;
  first: boolean;
  last: boolean;
}

export type MockSessionStatus = "PENDING" | "SUCCESS" | "FAILED";

export interface TransferInitiationResponse {
  referenceId: string;
  status: string;
}

export interface TransferSessionResponse {
  id: string;
  fromAccountRef: string;
  toAccountRef: string;
  amount: string;
  currency: string;
  status: MockSessionStatus;
  createdAt: string;
}

