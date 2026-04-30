import { useMutation } from "@tanstack/react-query";
import { Alert, Box, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { signup } from "../../shared/api/authApi";

export function SignupPage() {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const mutation = useMutation({ mutationFn: () => signup(email, password) });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    await mutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 4, maxWidth: 520, mx: "auto" }}>
      <Typography variant="h4" gutterBottom>
        Create your account
      </Typography>
      <Typography variant="body2" color="text.secondary" mb={3}>
        Sign up first, then verify your email from the mail inbox before login.
      </Typography>
      <Box component="form" onSubmit={submit}>
        <Stack spacing={2}>
          <TextField label="Email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
          <TextField
            label="Password"
            type="password"
            required
            helperText="8 to 100 characters"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <Button type="submit" variant="contained" disabled={mutation.isPending}>
            {mutation.isPending ? "Creating..." : "Sign Up"}
          </Button>
          {mutation.isSuccess && <Alert severity="success">Signup successful. Check your email for verification.</Alert>}
          {mutation.isError && <Alert severity="error">Signup failed. Please check your details and retry.</Alert>}
        </Stack>
      </Box>
    </Paper>
  );
}

