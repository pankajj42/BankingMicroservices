import { useMutation } from "@tanstack/react-query";
import { Alert, Button, MenuItem, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { initiateMockTransfer } from "../../shared/api/mockBankApi";
import type { MockSessionStatus } from "../../shared/types";

const statusOptions: MockSessionStatus[] = ["SUCCESS", "FAILED", "PENDING"];

export function MockTransferInitiatePage() {
  const [fromAccountRef, setFromAccountRef] = useState("EXT-001");
  const [toAccountRef, setToAccountRef] = useState("INTERNAL-ACCOUNT-ID");
  const [amount, setAmount] = useState("100.00");
  const [forcedStatus, setForcedStatus] = useState<MockSessionStatus>("SUCCESS");

  const mutation = useMutation({
    mutationFn: () =>
      initiateMockTransfer({
        fromAccountRef,
        toAccountRef,
        amount: Number(amount),
        currency: "INR",
        forcedStatus,
        callbackUrl: `${import.meta.env.VITE_MOCK_BASE_URL ?? "http://localhost:8090"}/mock/callback`,
      }),
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 3 }}>
      <Typography variant="h5" mb={2}>Mock External Outgoing Transfer</Typography>
      <Typography variant="body2" color="text.secondary" mb={2}>
        Approval/rejection is simulated through the forced status field because mock-service currently exposes an initiate endpoint rather than a separate review queue API.
      </Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="From Account Ref" required value={fromAccountRef} onChange={(e) => setFromAccountRef(e.target.value)} />
          <TextField label="To Account Ref" required value={toAccountRef} onChange={(e) => setToAccountRef(e.target.value)} />
          <TextField label="Amount" required value={amount} onChange={(e) => setAmount(e.target.value)} />
          <TextField select label="Forced Status" value={forcedStatus} onChange={(e) => setForcedStatus(e.target.value as MockSessionStatus)}>
            {statusOptions.map((option) => (
              <MenuItem key={option} value={option}>
                {option}
              </MenuItem>
            ))}
          </TextField>
          <Button type="submit" variant="contained">Initiate</Button>
        </Stack>
      </form>
      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="success">Created reference {mutation.data.referenceId}</Alert>}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Mock transfer initiation failed.</Alert>}
    </Paper>
  );
}

