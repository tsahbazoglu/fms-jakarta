import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ProgressSpinner } from 'primereact/progressspinner';
import { AuthProvider, useAuth } from './context/AuthContext';
import { AppLayout } from './components/AppLayout';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { DynamicFormPage } from './pages/DynamicFormPage';
import { SingleRecordFormPage } from './pages/SingleRecordFormPage';
import { PivotMatrixPage } from './pages/PivotMatrixPage';
import { PreferencesPage } from './pages/PreferencesPage';
import { ExportsPage } from './pages/ExportsPage';
import { SurveyPage } from './pages/SurveyPage';
import { MasakPage } from './pages/MasakPage';

const AppRoutes: React.FC = () => {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <div className="min-h-screen flex align-items-center justify-content-center surface-ground">
        <ProgressSpinner />
      </div>
    );
  }

  if (!user) {
    return <LoginPage />;
  }

  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/preferences" element={<PreferencesPage />} />
        <Route path="/exports" element={<ExportsPage />} />
        <Route path="/masak" element={<MasakPage />} />
        <Route path="/surveys/:surveyKey" element={<SurveyPage />} />
        <Route path="/forms/:projectKey/:formKey" element={<DynamicFormPage />} />
        <Route path="/page/:projectKey/:formKey" element={<SingleRecordFormPage />} />
        <Route path="/pivot/:projectKey/:formKey" element={<PivotMatrixPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
};

export const App: React.FC = () => (
  <AuthProvider>
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  </AuthProvider>
);

export default App;
