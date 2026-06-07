import type { TransferInitiationResponse, TransferSessionResponse } from "../types";
import { mockApi, unwrap } from "./http";

interface InitiateMockTransferPayload {
  fromAccountRef: string;
  toAccountRef: string;
  amount: number;
  currency: string;
}

interface IncomingTransferPayload {
  toAccountRef: string;
  amount: number;
  currency: string;
  partnerReferenceId?: string;
}

export function initiateMockTransfer(payload: InitiateMockTransferPayload) {
  return unwrap<TransferInitiationResponse>(mockApi.post("/mock/bank/transfer/initiate", payload));
}

export function simulateIncomingTransfer(payload: IncomingTransferPayload) {
  return unwrap<void>(mockApi.post("/mock/bank/transfer/incoming", payload));
}

export function listPendingTransfers() {
  return unwrap<TransferSessionResponse[]>(mockApi.get("/mock/bank/transfer/pending"));
}

export function approveTransfer(id: string) {
  return unwrap<TransferSessionResponse>(mockApi.post(`/mock/bank/transfer/${id}/approve`));
}

export function declineTransfer(id: string) {
  return unwrap<TransferSessionResponse>(mockApi.post(`/mock/bank/transfer/${id}/decline`));
}

