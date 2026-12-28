import React, { useEffect, useRef, useState } from 'react';
import { Card } from 'primereact/card';
import { InputText } from 'primereact/inputtext';
import { InputSwitch } from 'primereact/inputswitch';
import { Button } from 'primereact/button';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { UserPreferencesDto } from '../api/types';

export const PreferencesPage: React.FC = () => {
  const toast = useRef<Toast>(null);
  const [prefs, setPrefs] = useState<UserPreferencesDto>({});
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    void fmsApi
      .getPreferences()
      .then(setPrefs)
      .catch((err) => {
        const detail =
          err instanceof ApiClientError
            ? err.message
            : 'Tercihler yüklenirken bir hata oluştu.';
        toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
      });
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await fmsApi.updatePreferences(prefs);
      setPrefs(updated);
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: 'Kullanıcı tercihleri güncellendi.',
        life: 3000,
      });
    } catch (err) {
      const detail =
        err instanceof ApiClientError
          ? err.message
          : 'Tercihler kaydedilirken bir hata oluştu.';
      toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
    } finally {
      setSaving(false);
    }
  };

  return (
    <Card title="Kullanıcı Tercihleri" style={{ maxWidth: '34rem' }}>
      <Toast ref={toast} />
      <form onSubmit={handleSave} className="flex flex-column gap-3">
        <div className="flex flex-column gap-1">
          <label htmlFor="prefTheme" className="font-medium text-800">
            Tema
          </label>
          <InputText
            id="prefTheme"
            value={prefs.theme || ''}
            onChange={(e) => setPrefs((p) => ({ ...p, theme: e.target.value }))}
          />
        </div>

        <div className="flex flex-column gap-1">
          <label htmlFor="prefMenuMode" className="font-medium text-800">
            Menü Modu
          </label>
          <InputText
            id="prefMenuMode"
            value={prefs.menuMode || ''}
            onChange={(e) => setPrefs((p) => ({ ...p, menuMode: e.target.value }))}
          />
        </div>

        <div className="flex align-items-center gap-2">
          <InputSwitch
            inputId="prefDark"
            checked={Boolean(prefs.darkMode)}
            onChange={(e) => setPrefs((p) => ({ ...p, darkMode: Boolean(e.value) }))}
          />
          <label htmlFor="prefDark" className="font-medium text-800">
            Karanlık Mod
          </label>
        </div>

        <div className="flex justify-content-end">
          <Button type="submit" label="Kaydet" icon="pi pi-check" loading={saving} />
        </div>
      </form>
    </Card>
  );
};
