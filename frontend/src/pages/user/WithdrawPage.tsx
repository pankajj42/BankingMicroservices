import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useEffect, useState } from "react";
import { createTransaction } from "../../shared/api/bankingApi";
import { useIdempotencyStore } from "../../shared/utils/idempotency";

const FORM_ID = "withdraw-form";

export function WithdrawPage() {
  const [amount, setAmount] = useState("100.00");
  const [description, setDescription] = useState("ATM withdrawal");
  const ensureKey = useIdempotencyStore((state) => state.ensureKey);
  const clearKey = useIdempotencyStore((state) => state.clearKey);
  const [idempotencyKey, setIdempotencyKey] = useState("");

  useEffect(() => {
    setIdempotencyKey(ensureKey(FORM_ID));
  }, [ensureKey]);

  const mutation = useMutation({
    mutationFn: () =>
      createTransaction(idempotencyKey, {
        type: "WITHDRAW",
        amount: Number(amount),
        currency: "INR",
        description,
      }),
    onSuccess: () => clearKey(FORM_ID),
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3, maxWidth: 520 }}>
      <Typography variant="h5" mb={2}>Withdraw</Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <TextField label="Description" value={description} onChange={(e) => setDescription(e.target.value)} />
          <Button type="submit" variant="contained">Submit</Button>
        </Stack>
      </form>
      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="success">Withdrawal submitted.</Alert>}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Withdrawal failed.</Alert>}
    </Paper>
  );
}

