import type { ReactNode } from "react";
import { Navigate, Route, Routes } from "react-router";
import { useAuth } from "./auth/AuthContext";
import { Layout } from "./components/Layout";
import { PageLoader } from "./components/ui";
import { ApplicationPage } from "./pages/ApplicationPage";
import { AuthPage } from "./pages/AuthPage";
import { BoardPage } from "./pages/BoardPage";
import { InsightsPage } from "./pages/InsightsPage";
import { MatchReportPage } from "./pages/MatchReportPage";
import { ResumesPage } from "./pages/ResumesPage";

function RequireAuth({ children }: { children: ReactNode }) {
  const { user, ready } = useAuth();
  if (!ready) {
    return <PageLoader />;
  }
  return user ? children : <Navigate to="/login" replace />;
}

export function App() {
  const { user, ready } = useAuth();
  return (
    <Routes>
      <Route path="/login" element={ready && user ? <Navigate to="/" replace /> : <AuthPage mode="login" />} />
      <Route path="/register" element={ready && user ? <Navigate to="/" replace /> : <AuthPage mode="register" />} />
      <Route
        element={
          <RequireAuth>
            <Layout />
          </RequireAuth>
        }
      >
        <Route index element={<BoardPage />} />
        <Route path="applications/:id" element={<ApplicationPage />} />
        <Route path="resumes" element={<ResumesPage />} />
        <Route path="match-reports/:id" element={<MatchReportPage />} />
        <Route path="insights" element={<InsightsPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
