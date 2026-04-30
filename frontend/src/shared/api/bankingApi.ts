import type {
  AccountResponse,
  SpringPage,
  TransactionResponse,
  TransactionStatus,
  TransactionStatusResponse,
  TransactionType,
} from "../types";
import { gatewayApi, unwrap } from "./http";

export interface CreateTransactionPayload {
  type: TransactionType;
  amount: number;
  currency: string;
  description?: string;
  targetAccountId?: string;
  externalAccountRef?: string;
  returnUrl?: string;
  callbackUrl?: string;
}

export function getMyAccount() {
  return unwrap<AccountResponse>(gatewayApi.get("/accounts/me"));
}

export function listTransactions(params: {
  page: number;
  size: number;
  type?: TransactionType;
  status?: TransactionStatus;
}) {
  return unwrap<SpringPage<TransactionResponse>>(gatewayApi.get("/transactions", { params }));
}

export function getTransactionStatus(id: string) {
  return unwrap<TransactionStatusResponse>(gatewayApi.get(`/transactions/${id}/status`));
}

export function createTransaction(idempotencyKey: string, payload: CreateTransactionPayload) {
  return unwrap<TransactionResponse>(
    gatewayApi.post("/transactions", payload, {
      headers: {
        "Idempotency-Key": idempotencyKey,
      },
    }),
  );
}

