import React, { useEffect, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { ProgressBar } from 'primereact/progressbar';
import { subscribeApiLoading } from './api/client';
import { AuthProvider, useAuth } from './context/AuthContext';
import { AppLayout } from './components/AppLayout';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { DynamicFormPage } from './pages/DynamicFormPage';
import { FreeDesignFormPage } from './pages/FreeDesignFormPage';
import { SingleRecordFormPage } from './pages/SingleRecordFormPage';
import { PivotMatrixPage } from './pages/PivotMatrixPage';
import { PreferencesPage } from './pages/PreferencesPage';
import { ExportsPage } from './pages/ExportsPage';
import { SurveyPage } from './pages/SurveyPage';
import { MasakPage } from './pages/MasakPage';

const GlobalProgressBar: React.FC = () => {
  const [visible, setVisible] = useState(false);

  useEffect(() => {
    let timer: ReturnType<typeof setTimeout> | null = null;
    const unsubscribe = subscribeApiLoading((active) => {
      if (active) {
        if (!timer) {
          timer = setTimeout(() => {
            timer = null;
            setVisible(true);
          }, 120);
        }
      } else {
        if (timer) {
          clearTimeout(timer);
          timer = null;
        }
        setVisible(false);
      }
    });
    return () => {
      if (timer) clearTimeout(timer);
      unsubscribe();
    };
  }, []);

  return (
    <div className={`fms-top-progress${visible ? ' is-active' : ''}`} aria-hidden="true">
      <div className="fms-top-progress-bar" />
    </div>
  );
};

const AppRoutes: React.FC = () => {
  const { user, loading } = useAuth();

  if (loading) {
    return (
      <div className="min-h-screen flex flex-column align-items-center justify-content-center surface-ground p-4">
        <div className="w-full" style={{ maxWidth: '22rem' }}>
          <div className="text-center text-sm text-600 mb-2">Yükleniyor...</div>
          <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
        </div>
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
        <Route path="/free-forms/:projectKey/:formKey" element={<FreeDesignFormPage />} />
        <Route path="/page/:projectKey/:formKey" element={<SingleRecordFormPage />} />
        <Route path="/pivot/:projectKey/:formKey" element={<PivotMatrixPage />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
};

export const App: React.FC = () => (
  <AuthProvider>
    <GlobalProgressBar />
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  </AuthProvider>
);

export default App;
