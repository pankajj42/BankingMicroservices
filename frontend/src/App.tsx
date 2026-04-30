import { Navigate, Route, Routes } from "react-router-dom";
import { MockBankLayout } from "./components/MockBankLayout";
import { ProtectedRoute } from "./components/ProtectedRoute";
import { UserPortalLayout } from "./components/UserPortalLayout";
import { MockIncomingTransferPage } from "./pages/mock/MockIncomingTransferPage";
import { MockTransferInitiatePage } from "./pages/mock/MockTransferInitiatePage";
import { DashboardPage } from "./pages/user/DashboardPage";
import { DepositPage } from "./pages/user/DepositPage";
import { DepositReturnPage } from "./pages/user/DepositReturnPage";
import { ExternalTransferPage } from "./pages/user/ExternalTransferPage";
import { InternalTransferPage } from "./pages/user/InternalTransferPage";
import { LoginPage } from "./pages/user/LoginPage";
import { SignupPage } from "./pages/user/SignupPage";
import { TransactionsPage } from "./pages/user/TransactionsPage";
import { VerifyEmailPage } from "./pages/user/VerifyEmailPage";
import { WithdrawPage } from "./pages/user/WithdrawPage";

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Navigate to="/app/login" replace />} />

      <Route path="/app/login" element={<LoginPage />} />
      <Route path="/app/signup" element={<SignupPage />} />
      <Route path="/app/verify-email" element={<VerifyEmailPage />} />

      <Route element={<ProtectedRoute />}>
        <Route path="/app" element={<UserPortalLayout />}>
          <Route path="dashboard" element={<DashboardPage />} />
          <Route path="transactions" element={<TransactionsPage />} />
          <Route path="deposit" element={<DepositPage />} />
          <Route path="deposit/return" element={<DepositReturnPage />} />
          <Route path="withdraw" element={<WithdrawPage />} />
          <Route path="transfer/internal" element={<InternalTransferPage />} />
          <Route path="transfer/external" element={<ExternalTransferPage />} />
        </Route>
      </Route>

      <Route path="/mock-bank" element={<MockBankLayout />}>
        <Route index element={<Navigate to="transfer/initiate" replace />} />
        <Route path="transfer/initiate" element={<MockTransferInitiatePage />} />
        <Route path="transfer/incoming" element={<MockIncomingTransferPage />} />
      </Route>

      <Route path="*" element={<Navigate to="/app/login" replace />} />
    </Routes>
  );
}

