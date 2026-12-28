import React, { useState } from 'react';
import { Card } from 'primereact/card';
import { InputTextarea } from 'primereact/inputtextarea';
import { Button } from 'primereact/button';
import { Message } from 'primereact/message';
import { useAuth } from '../context/AuthContext';

export const LoginPage: React.FC = () => {
  const { signInWithToken, refresh, error } = useAuth();
  const [token, setToken] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleTokenSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token.trim()) return;
    setSubmitting(true);
    try {
      await signInWithToken(token.trim());
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex align-items-center justify-content-center surface-ground p-3">
      <Card
        title="FMS Oturum Açma"
        subTitle="OIDC Bearer JWT veya mevcut sunucu oturumu ile devam edin"
        className="w-full"
        style={{ maxWidth: '34rem' }}
      >
        {error && <Message severity="error" text={error} className="w-full mb-3" />}

        <form onSubmit={handleTokenSubmit} className="flex flex-column gap-3">
          <div className="flex flex-column gap-2">
            <label htmlFor="bearerToken" className="font-medium text-800">
              OIDC Bearer JWT
            </label>
            <InputTextarea
              id="bearerToken"
              rows={4}
              value={token}
              onChange={(e) => setToken(e.target.value)}
              placeholder="eyJhbGciOi..."
              autoResize
            />
          </div>

          <div className="flex gap-2 justify-content-end">
            <Button
              type="button"
              label="Mevcut Oturumu Kontrol Et"
              icon="pi pi-refresh"
              severity="secondary"
              outlined
              onClick={() => void refresh()}
            />
            <Button
              type="submit"
              label="Giriş Yap"
              icon="pi pi-sign-in"
              loading={submitting}
              disabled={!token.trim()}
            />
          </div>
        </form>
      </Card>
    </div>
  );
};
