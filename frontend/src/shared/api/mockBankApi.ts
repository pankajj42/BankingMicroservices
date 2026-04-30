import type { MockSessionStatus, TransferInitiationResponse } from "../types";
import { mockApi, unwrap } from "./http";

interface InitiateMockTransferPayload {
  fromAccountRef: string;
  toAccountRef: string;
  amount: number;
  currency: string;
  callbackUrl?: string;
  forcedStatus?: MockSessionStatus;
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

