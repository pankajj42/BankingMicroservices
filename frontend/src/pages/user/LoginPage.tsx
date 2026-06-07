import { useMutation } from "@tanstack/react-query";
import { Alert, Button, Paper, Stack, TextField, Typography } from "@mui/material";
import { FormEvent, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { initiateLogin, verifyOtp } from "../../shared/api/authApi";
import { useAuthStore } from "../../shared/store/authStore";

export function LoginPage() {
  const [email, setEmail] = useState("");
  const [otpCode, setOtpCode] = useState("");
  const [otpRequested, setOtpRequested] = useState(false);
  const [accountNotFound, setAccountNotFound] = useState(false);
  const navigate = useNavigate();
  const login = useAuthStore((state) => state.login);

  const initiateMutation = useMutation({
    mutationFn: () => initiateLogin(email),
    onSuccess: () => {
      setOtpRequested(true);
      setAccountNotFound(false);
    },
    onError: (error: any) => {
      // Check if error indicates user not found (typically 404 or specific message)
      if (error.response?.status === 404 || error.response?.data?.message?.includes("not found")) {
        setAccountNotFound(true);
      }
    },
  });

  const verifyMutation = useMutation({
    mutationFn: () => verifyOtp(email, otpCode),
    onSuccess: (token) => {
      login(token.accessToken);
      navigate("/app/dashboard");
    },
  });

  const initiateSubmit = async (event: FormEvent) => {
    event.preventDefault();
    await initiateMutation.mutateAsync();
  };

  const verifySubmit = async (event: FormEvent) => {
    event.preventDefault();
    await verifyMutation.mutateAsync();
  };

  return (
    <Paper sx={{ p: 4, maxWidth: 520, mx: "auto" }}>
      <Typography variant="h4" gutterBottom>
        OTP Login
      </Typography>
      <Stack spacing={2}>
        <form onSubmit={initiateSubmit}>
          <Stack spacing={2}>
            <TextField label="Email" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
            <Button type="submit" variant="outlined" disabled={initiateMutation.isPending}>
              {initiateMutation.isPending ? "Sending OTP..." : "Send OTP"}
            </Button>
          </Stack>
        </form>

        <form onSubmit={verifySubmit}>
          <Stack spacing={2}>
            <TextField
              label="OTP Code"
              value={otpCode}
              required
              inputProps={{ maxLength: 6 }}
              onChange={(e) => setOtpCode(e.target.value)}
            />
            <Button type="submit" variant="contained" disabled={!otpRequested || verifyMutation.isPending}>
              {verifyMutation.isPending ? "Verifying..." : "Verify OTP"}
            </Button>
          </Stack>
        </form>

        {otpRequested && <Alert severity="info">OTP sent. Check your mail inbox.</Alert>}
        {accountNotFound && (
          <Alert severity="warning">
            No account found for this email.{" "}
            <Link to="/app/signup" style={{ color: "inherit", textDecoration: "underline" }}>
              Create an account here
            </Link>
          </Alert>
        )}
        {initiateMutation.isError && !accountNotFound && <Alert severity="error">Could not send OTP.</Alert>}
        {verifyMutation.isError && <Alert severity="error">OTP verification failed.</Alert>}
        <Typography variant="body2">
          New user? <Link to="/app/signup">Create account</Link>
        </Typography>
      </Stack>
    </Paper>
  );
}

