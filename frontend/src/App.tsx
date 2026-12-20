import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import axios from 'axios';
import { useState } from 'react';
import { Route, Routes } from 'react-router-dom';
import { AuthProvider } from './auth/AuthContext';
import { ProtectedRoute, PublicOnlyRoute } from './auth/ProtectedRoute';
import { Layout } from './components/Layout';
import { ToastProvider } from './components/Toast';
import { ApplicationDetailPage } from './pages/ApplicationDetailPage';
import { ApplicationEditPage, ApplicationNewPage } from './pages/ApplicationFormPages';
import { ApplicationsPage } from './pages/ApplicationsPage';
import { LoginPage, RegisterPage, PasswordResetRequestPage, PasswordResetConfirmPage } from './pages/AuthPages';
import { MatchesPage } from './pages/MatchesPage';
import { DashboardPage } from './pages/DashboardPage';
import { DiscoverPage } from './pages/DiscoverPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { InterviewPreparationPage } from './pages/InterviewPreparationPage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { ResumePage } from './pages/ResumePage';
import { ResumeAnalysisPage } from './pages/ResumeAnalysisPage';
import { HomeRoute } from './pages/LandingPage';
import { ProfilePage } from './pages/ProfilePage';
import { CareerGuidancePage } from './pages/CareerGuidancePage';


function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 15_000,
        refetchOnWindowFocus: false,
        // Never retry 4xx (not found, validation, auth): retrying cannot fix them.
        retry: (failureCount, error) =>
          !(axios.isAxiosError(error) && error.response && error.response.status < 500) && failureCount < 2,
      },
    },
  });
}

/** Router-agnostic: main.tsx supplies BrowserRouter, tests supply MemoryRouter. */
export default function App({ queryClient }: { queryClient?: QueryClient }) {
  const [client] = useState(() => queryClient ?? createQueryClient());
  return (
    <QueryClientProvider client={client}>
      <ToastProvider>
        <AuthProvider>
          <Routes>
            <Route path="/" element={<HomeRoute />} />
            <Route element={<PublicOnlyRoute />}>
              <Route path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterPage />} />
              <Route path="/password-reset" element={<PasswordResetRequestPage />} />
              <Route path="/reset-password" element={<PasswordResetConfirmPage />} />
            </Route>
            <Route element={<ProtectedRoute />}>
              <Route element={<Layout />}>
                <Route path="/dashboard" element={<DashboardPage />} />
                <Route path="/profile" element={<ProfilePage />} />
                <Route path="/applications" element={<ApplicationsPage />} />
                <Route path="/discover" element={<DiscoverPage />} />
                <Route path="/matches" element={<MatchesPage />} />
                <Route path="/career-guidance" element={<CareerGuidancePage />} />
                <Route path="/notifications" element={<NotificationsPage />} />
                <Route path="/analytics" element={<AnalyticsPage />} />
                <Route path="/resumes" element={<ResumePage />} />
                <Route path="/resumes/:id/analysis" element={<ResumeAnalysisPage />} />
                <Route path="/applications/new" element={<ApplicationNewPage />} />
                <Route path="/applications/:id" element={<ApplicationDetailPage />} />
                <Route path="/applications/:id/interview-prep" element={<InterviewPreparationPage />} />
                <Route path="/applications/:id/edit" element={<ApplicationEditPage />} />
                <Route path="*" element={<NotFoundPage />} />
              </Route>
            </Route>
          </Routes>
        </AuthProvider>
      </ToastProvider>
    </QueryClientProvider>
  );
}
