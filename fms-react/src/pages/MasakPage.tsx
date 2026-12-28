import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { Tag } from 'primereact/tag';
import { ProgressBar } from 'primereact/progressbar';
import { Dialog } from 'primereact/dialog';
import { InputTextarea } from 'primereact/inputtextarea';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { MasakRiskItemDto, MasakRisksResponse } from '../api/types';

export const MasakPage: React.FC = () => {
  const toast = useRef<Toast>(null);

  const [data, setData] = useState<MasakRisksResponse | null>(null);
  const [loading, setLoading] = useState(false);

  const [activeRisk, setActiveRisk] = useState<MasakRiskItemDto | null>(null);
  const [jsonPayload, setJsonPayload] = useState('{}');
  const [saving, setSaving] = useState(false);

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadRisks = useCallback(async () => {
    setLoading(true);
    try {
      const res = await fmsApi.listMasakRisks();
      setData(res);
    } catch (err) {
      showError(err, 'MASAK risk listesi yüklenirken bir hata oluştu.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadRisks();
  }, [loadRisks]);

  const openRisk = async (item: MasakRiskItemDto) => {
    setActiveRisk(item);
    try {
      const detail = await fmsApi.getMasakRiskDetail(item.code);
      setJsonPayload(JSON.stringify(detail.data || {}, null, 2));
    } catch (err) {
      setJsonPayload('{}');
      showError(err, 'Risk detayı okunurken bir hata oluştu.');
    }
  };

  const handleSave = async () => {
    if (!activeRisk) return;
    let parsed: Record<string, unknown>;
    try {
      parsed = JSON.parse(jsonPayload) as Record<string, unknown>;
    } catch {
      toast.current?.show({
        severity: 'warn',
        summary: 'Geçersiz JSON',
        detail: 'Lütfen geçerli bir JSON nesnesi girin.',
        life: 3500,
      });
      return;
    }

    setSaving(true);
    try {
      await fmsApi.saveMasakRisk(activeRisk.code, parsed);
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: `${activeRisk.code} risk değerlendirmesi kaydedildi.`,
        life: 3000,
      });
      setActiveRisk(null);
      await loadRisks();
    } catch (err) {
      showError(err, 'Risk değerlendirmesi kaydedilirken bir hata oluştu.');
    } finally {
      setSaving(false);
    }
  };

  const percent =
    data && data.totalRequired > 0
      ? Math.round((data.submittedCount / data.totalRequired) * 100)
      : 0;

  return (
    <Card title="MASAK Risk Değerlendirmesi" subTitle="/api/v1/masak/risks">
      <Toast ref={toast} />

      {data && (
        <div className="mb-4">
          <div className="flex justify-content-between align-items-center mb-2">
            <span className="font-medium text-800">
              Tamamlanan: {data.submittedCount} / {data.totalRequired}
            </span>
            <Tag
              value={data.completed ? 'Tamamlandı' : 'Devam Ediyor'}
              severity={data.completed ? 'success' : 'warning'}
            />
          </div>
          <ProgressBar value={percent} />
        </div>
      )}

      <DataTable
        value={data?.risks || []}
        loading={loading}
        size="small"
        stripedRows
        emptyMessage="Risk faktörü bulunamadı."
      >
        <Column field="code" header="Kod" style={{ width: '9rem' }} />
        <Column
          field="description"
          header="Açıklama"
          body={(row: MasakRiskItemDto) => (
            <span className={row.categoryHeader ? 'font-bold text-900' : ''}>
              {row.description}
            </span>
          )}
        />
        <Column
          header="Durum"
          style={{ width: '9rem' }}
          body={(row: MasakRiskItemDto) =>
            row.categoryHeader ? null : (
              <Tag
                value={row.submitted ? 'Kaydedildi' : 'Bekliyor'}
                severity={row.submitted ? 'success' : 'secondary'}
              />
            )
          }
        />
        <Column
          header="İşlem"
          style={{ width: '7rem' }}
          body={(row: MasakRiskItemDto) =>
            row.categoryHeader ? null : (
              <Button
                icon="pi pi-pencil"
                rounded
                text
                size="small"
                onClick={() => void openRisk(row)}
              />
            )
          }
        />
      </DataTable>

      <Dialog
        header={activeRisk ? `${activeRisk.code} — ${activeRisk.description}` : ''}
        visible={activeRisk !== null}
        style={{ width: '40rem', maxWidth: '95vw' }}
        onHide={() => setActiveRisk(null)}
        footer={
          <div className="flex justify-content-end gap-2">
            <Button
              label="İptal"
              severity="secondary"
              outlined
              onClick={() => setActiveRisk(null)}
            />
            <Button
              label="Kaydet"
              icon="pi pi-check"
              loading={saving}
              onClick={() => void handleSave()}
            />
          </div>
        }
      >
        <InputTextarea
          rows={12}
          className="w-full font-mono text-sm"
          value={jsonPayload}
          onChange={(e) => setJsonPayload(e.target.value)}
        />
      </Dialog>
    </Card>
  );
};
