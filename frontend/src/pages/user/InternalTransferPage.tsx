import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useEffect, useState } from "react";
import { createTransaction } from "../../shared/api/bankingApi";
import { useIdempotencyStore } from "../../shared/utils/idempotency";

const FORM_ID = "internal-transfer-form";

export function InternalTransferPage() {
  const [amount, setAmount] = useState("100.00");
  const [targetAccountId, setTargetAccountId] = useState("");
  const ensureKey = useIdempotencyStore((state) => state.ensureKey);
  const clearKey = useIdempotencyStore((state) => state.clearKey);
  const [idempotencyKey, setIdempotencyKey] = useState("");

  useEffect(() => {
    setIdempotencyKey(ensureKey(FORM_ID));
  }, [ensureKey]);

  const mutation = useMutation({
    mutationFn: () =>
      createTransaction(idempotencyKey, {
        type: "TRANSFER_INTERNAL",
        amount: Number(amount),
        currency: "INR",
        targetAccountId,
      }),
    onSuccess: () => clearKey(FORM_ID),
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3, maxWidth: 520 }}>
      <Typography variant="h5" mb={2}>Internal Transfer</Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="Target Account ID" required value={targetAccountId} onChange={(e) => setTargetAccountId(e.target.value)} />
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <Button type="submit" variant="contained">Transfer</Button>
        </Stack>
      </form>
      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="success">Transfer completed.</Alert>}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Transfer failed.</Alert>}
    </Paper>
  );
}

