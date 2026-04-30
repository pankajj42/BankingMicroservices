import { Alert, CircularProgress, Paper, Stack, Typography } from "@mui/material";
import { useSearchParams } from "react-router-dom";
import { usePollTransaction } from "../../shared/hooks/usePollTransaction";

export function DepositReturnPage() {
  const [params] = useSearchParams();
  const transactionId =
    params.get("transactionId") ??
    (typeof window !== "undefined" ? sessionStorage.getItem("lastDepositTxnId") ?? undefined : undefined);
  const { data, isLoading, isError } = usePollTransaction(transactionId);

  return (
    <Paper sx={{ p: 3, maxWidth: 700 }}>
      <Typography variant="h5" mb={2}>
        Deposit Status
      </Typography>
      <Stack spacing={1}>
        <Typography>Transaction ID: {transactionId ?? "Not provided"}</Typography>
        {isLoading && <CircularProgress size={24} />}
        {isError && <Alert severity="error">Could not fetch transaction status.</Alert>}
        {data && <Alert severity={data.status === "COMPLETED" ? "success" : data.status === "FAILED" ? "error" : "info"}>Status: {data.status}</Alert>}
      </Stack>
    </Paper>
  );
}

