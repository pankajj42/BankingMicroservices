import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useEffect, useState } from "react";
import { createTransaction } from "../../shared/api/bankingApi";
import { usePollTransaction } from "../../shared/hooks/usePollTransaction";
import { useIdempotencyStore } from "../../shared/utils/idempotency";

const FORM_ID = "external-transfer-form";

export function ExternalTransferPage() {
  const [amount, setAmount] = useState("100.00");
  const [externalAccountRef, setExternalAccountRef] = useState("EXT-BANK-001");
  const [txId, setTxId] = useState<string>();

  const ensureKey = useIdempotencyStore((state) => state.ensureKey);
  const clearKey = useIdempotencyStore((state) => state.clearKey);
  const [idempotencyKey, setIdempotencyKey] = useState("");

  useEffect(() => {
    setIdempotencyKey(ensureKey(FORM_ID));
  }, [ensureKey]);

  const mutation = useMutation({
    mutationFn: () =>
      createTransaction(idempotencyKey, {
        type: "TRANSFER_EXTERNAL_OUT",
        amount: Number(amount),
        currency: "INR",
        externalAccountRef,
        callbackUrl: `${import.meta.env.VITE_MOCK_BASE_URL ?? "http://localhost:8090"}/mock/callback`,
      }),
    onSuccess: (tx) => {
      clearKey(FORM_ID);
      setTxId(tx.id);
    },
  });

  const poll = usePollTransaction(txId);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3, maxWidth: 620 }}>
      <Typography variant="h5" mb={2}>External Transfer</Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="External Account Reference" required value={externalAccountRef} onChange={(e) => setExternalAccountRef(e.target.value)} />
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <Button type="submit" variant="contained">Start Transfer</Button>
        </Stack>
      </form>

      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="info">Transfer started. Polling status...</Alert>}
      {txId && poll.data && (
        <Alert
          sx={{ mt: 2 }}
          severity={poll.data.status === "COMPLETED" ? "success" : poll.data.status === "FAILED" || poll.data.status === "EXPIRED" ? "error" : "info"}
        >
          Transaction {txId}: {poll.data.status}
        </Alert>
      )}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Failed to initiate external transfer.</Alert>}
    </Paper>
  );
}

