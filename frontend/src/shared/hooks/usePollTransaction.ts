import { useQuery } from "@tanstack/react-query";
import { getTransactionStatus } from "../api/bankingApi";
import type { TransactionStatus } from "../types";

const terminalStatuses: TransactionStatus[] = ["COMPLETED", "FAILED", "EXPIRED"];

export function usePollTransaction(transactionId?: string) {
  return useQuery({
    queryKey: ["transaction-status", transactionId],
    queryFn: () => getTransactionStatus(transactionId!),
    enabled: Boolean(transactionId),
    refetchInterval: (query) => {
      const status = query.state.data?.status;
      return status && terminalStatuses.includes(status) ? false : 3000;
    },
  });
}

