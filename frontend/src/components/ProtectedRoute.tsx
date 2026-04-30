import { Navigate, Outlet, useLocation } from "react-router-dom";
import { useAuthStore } from "../shared/store/authStore";

export function ProtectedRoute() {
  const token = useAuthStore((state) => state.token);
  const location = useLocation();

  if (!token) {
    return <Navigate to="/app/login" state={{ from: location }} replace />;
  }

  return <Outlet />;
}

