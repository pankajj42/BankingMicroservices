import type { AuthTokenResponse } from "../types";
import { gatewayApi, unwrap } from "./http";

export function signup(email: string, password: string) {
  return unwrap<void>(gatewayApi.post("/auth/signup", { email, password }));
}

export function initiateLogin(email: string) {
  return unwrap<void>(gatewayApi.post("/auth/login/initiate", { email }));
}

export function verifyOtp(email: string, otpCode: string) {
  return unwrap<AuthTokenResponse>(gatewayApi.post("/auth/login/verify-otp", { email, otpCode }));
}

export function verifyEmailToken(token: string) {
  return unwrap<void>(gatewayApi.get("/auth/verify-email", { params: { token } }));
}

