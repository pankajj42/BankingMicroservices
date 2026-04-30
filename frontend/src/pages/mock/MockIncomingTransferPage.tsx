import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { simulateIncomingTransfer } from "../../shared/api/mockBankApi";

export function MockIncomingTransferPage() {
  const [toAccountRef, setToAccountRef] = useState("INTERNAL-ACCOUNT-ID");
  const [amount, setAmount] = useState("100.00");
  const [partnerReferenceId, setPartnerReferenceId] = useState("EXT-INCOMING-001");

  const mutation = useMutation({
    mutationFn: () =>
      simulateIncomingTransfer({
        toAccountRef,
        amount: Number(amount),
        currency: "INR",
        partnerReferenceId,
      }),
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3 }}>
      <Typography variant="h5" mb={2}>Mock Incoming Transfer</Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="Destination Account Ref" required value={toAccountRef} onChange={(e) => setToAccountRef(e.target.value)} />
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <TextField label="Partner Reference ID" value={partnerReferenceId} onChange={(e) => setPartnerReferenceId(e.target.value)} />
          <Button type="submit" variant="contained">Send Incoming Transfer</Button>
        </Stack>
      </form>
      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="success">Incoming transfer webhook dispatched.</Alert>}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Incoming transfer simulation failed.</Alert>}
    </Paper>
  );
}

