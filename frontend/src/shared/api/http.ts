import axios from "axios";
import { useAuthStore } from "../store/authStore";
import type { ApiResponse } from "../types";

const gatewayBaseUrl = import.meta.env.VITE_GATEWAY_BASE_URL ?? "http://localhost:8080";
const mockBaseUrl = import.meta.env.VITE_MOCK_BASE_URL ?? "http://localhost:8090";

export const gatewayApi = axios.create({
  baseURL: gatewayBaseUrl,
  timeout: 15000,
});

export const mockApi = axios.create({
  baseURL: mockBaseUrl,
  timeout: 15000,
});

gatewayApi.interceptors.request.use((config) => {
  const token = useAuthStore.getState().token;
  if (token) {
    config.headers['Authorization'] = `Bearer ${token}`;
  }
  return config;
});

gatewayApi.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401) {
      // Token is invalid or expired, clear auth state
      const { logout } = useAuthStore.getState();
      logout();
    }
    return Promise.reject(error);
  }
);

export async function unwrap<T>(promise: Promise<{ data: ApiResponse<T> }>): Promise<T> {
  const response = await promise;
  return response.data.data;
}

