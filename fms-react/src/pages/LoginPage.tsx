import React from 'react';
import { Card } from 'primereact/card';
import { Button } from 'primereact/button';
import { Message } from 'primereact/message';
import { ProgressBar } from 'primereact/progressbar';
import { useAuth } from '../context/AuthContext';

export const LoginPage: React.FC = () => {
  const { redirectToOidcLogin, error } = useAuth();

  return (
    <div className="min-h-screen flex align-items-center justify-content-center surface-ground p-3">
      <Card
        title="FMS Oturum Açma"
        subTitle="dadhawk-auth kimlik doğrulama servisine yönlendiriliyorsunuz..."
        className="w-full text-center"
        style={{ maxWidth: '30rem' }}
      >
        {error && <Message severity="error" text={error} className="w-full mb-3" />}

        <div className="flex flex-column align-items-center gap-3">
          <ProgressBar mode="indeterminate" style={{ height: '4px', width: '100%' }} />
          <Button
            label="dadhawk-auth ile Giriş Yap"
            icon="pi pi-sign-in"
            onClick={redirectToOidcLogin}
          />
        </div>
      </Card>
    </div>
  );
};
