import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { verifyEmailToken } from "../../shared/api/authApi";

export function VerifyEmailPage() {
  const [token, setToken] = useState("");
  const mutation = useMutation({ mutationFn: () => verifyEmailToken(token) });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 4, maxWidth: 520, mx: "auto" }}>
      <Typography variant="h5" gutterBottom>
        Verify Email Token
      </Typography>
      <form onSubmit={submit}>
        <Stack spacing={2}>
          <TextField
            label="Verification token"
            required
            value={token}
            onChange={(e) => setToken(e.target.value)}
          />
          <Button type="submit" variant="contained" disabled={mutation.isPending}>
            Verify
          </Button>
        </Stack>
      </form>
      {mutation.isSuccess && <Alert sx={{ mt: 2 }} severity="success">Email verified successfully.</Alert>}
      {mutation.isError && <Alert sx={{ mt: 2 }} severity="error">Verification failed.</Alert>}
    </Paper>
  );
}

