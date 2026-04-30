import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useEffect, useState } from "react";
import { createTransaction } from "../../shared/api/bankingApi";
import { useIdempotencyStore } from "../../shared/utils/idempotency";

const FORM_ID = "deposit-form";

export function DepositPage() {
  const [amount, setAmount] = useState("100.00");
  const ensureKey = useIdempotencyStore((state) => state.ensureKey);
  const clearKey = useIdempotencyStore((state) => state.clearKey);
  const [idempotencyKey, setIdempotencyKey] = useState("");

  useEffect(() => {
    setIdempotencyKey(ensureKey(FORM_ID));
  }, [ensureKey]);

  const mutation = useMutation({
    mutationFn: () =>
      createTransaction(idempotencyKey, {
        type: "DEPOSIT",
        amount: Number(amount),
        currency: "INR",
        returnUrl: `${window.location.origin}/app/deposit/return`,
      }),
    onSuccess: (tx) => {
      clearKey(FORM_ID);
      sessionStorage.setItem("lastDepositTxnId", tx.id);
      const paymentUrl = tx.metadata?.paymentUrl;
      if (typeof paymentUrl === "string") {
        window.location.href = paymentUrl;
      }
    },
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3, maxWidth: 520 }}>
      <Typography variant="h5" mb={2}>
        Deposit Funds
      </Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <TextField label="Idempotency Key" value={idempotencyKey} InputProps={{ readOnly: true }} />
          <Button type="submit" variant="contained" disabled={mutation.isPending}>
            {mutation.isPending ? "Creating session..." : "Continue to payment"}
          </Button>
        </Stack>
      </form>
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Deposit initiation failed.</Alert>}
    </Paper>
  );
}

