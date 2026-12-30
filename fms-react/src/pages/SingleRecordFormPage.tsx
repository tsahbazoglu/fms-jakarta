import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { Button } from 'primereact/button';
import { Tag } from 'primereact/tag';
import { Toast } from 'primereact/toast';
import { ProgressBar } from 'primereact/progressbar';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, FormFieldDto } from '../api/types';
import { RecordDetailDrawer } from '../components/RecordDetailDrawer';
import { DynamicFieldInput } from '../components/DynamicFieldInput';

/**
 * 1D Single-Record Page Form view (FMS {@code dimension === 0}, corresponding to JSF {@code CrudOneDim}).
 */
export const SingleRecordFormPage: React.FC = () => {
  const { projectKey = '', formKey = '' } = useParams();
  const toast = useRef<Toast>(null);

  const [metadata, setMetadata] = useState<FormDefinitionDto | null>(null);
  const [recordId, setRecordId] = useState<string | null>(null);
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [initialDraft, setInitialDraft] = useState<Record<string, string>>({});
  const [displayLabels, setDisplayLabels] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);

  const visibleFields: FormFieldDto[] = useMemo(
    () => (metadata?.fields || []).filter((f) => f.rendered !== false),
    [metadata]
  );

  const isDirty = useMemo(
    () => visibleFields.some((f) => (draft[f.key] ?? '') !== (initialDraft[f.key] ?? '')),
    [visibleFields, draft, initialDraft]
  );

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadForm = useCallback(async () => {
    if (!projectKey || !formKey) return;
    setLoading(true);
    try {
      const [metaRes, recRes] = await Promise.allSettled([
        fmsApi.getFormMetadata(projectKey, formKey),
        fmsApi.listFormRecords(projectKey, formKey, 0, 1),
      ]);

      if (metaRes.status === 'fulfilled') {
        setMetadata(metaRes.value);
      } else {
        setMetadata(null);
        showError(metaRes.reason, 'Form tanımı yüklenirken bir hata oluştu.');
      }

      if (recRes.status === 'fulfilled' && recRes.value.items?.length > 0) {
        const first = recRes.value.items[0];
        setRecordId(String(first._id ?? first.id ?? '') || null);
        const nextDraft: Record<string, string> = {};
        const nextLabels: Record<string, string> = {};
        for (const [k, v] of Object.entries(first)) {
          if (k.endsWith('_label')) {
            nextLabels[k.slice(0, -6)] = v != null ? String(v) : '';
          } else {
            nextDraft[k] = v != null ? String(v) : '';
          }
        }
        setDraft(nextDraft);
        setInitialDraft(nextDraft);
        setDisplayLabels(nextLabels);
      } else {
        setRecordId(null);
        setDraft({});
        setInitialDraft({});
        setDisplayLabels({});
      }
    } finally {
      setLoading(false);
    }
  }, [projectKey, formKey]);

  useEffect(() => {
    void loadForm();
  }, [loadForm]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const missingRequired = visibleFields.filter(
      (f) => f.required && !f.readonly && !f.readOnly && (!draft[f.key] || String(draft[f.key]).trim() === '')
    );
    if (missingRequired.length > 0) {
      const names = missingRequired.map((f) => f.shortName || f.name || f.key).join(', ');
      toast.current?.show({
        severity: 'warn',
        summary: 'Eksik Zorunlu Alan',
        detail: `Lütfen zorunlu alanları doldurunuz: ${names}`,
        life: 4000,
      });
      return;
    }

    setSaving(true);
    try {
      const payload: Record<string, unknown> = {};
      for (const f of visibleFields) {
        if (!f.readonly && !f.readOnly && draft[f.key] !== undefined) {
          payload[f.key] = draft[f.key];
        }
      }
      if (recordId) {
        await fmsApi.updateFormRecord(projectKey, formKey, recordId, payload);
        toast.current?.show({ severity: 'success', summary: 'Güncellendi', detail: 'Form kaydı güncellendi.', life: 3000 });
      } else {
        await fmsApi.createFormRecord(projectKey, formKey, payload);
        toast.current?.show({ severity: 'success', summary: 'Kaydedildi', detail: 'Form kaydı oluşturuldu.', life: 3000 });
      }
      await loadForm();
    } catch (err) {
      showError(err, 'Kaydetme işlemi sırasında bir hata oluştu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="flex flex-column gap-3">
      <Toast ref={toast} />

      <div className="fms-page-header">
        <div className="flex align-items-center gap-3">
          <div className="fms-page-header-icon">
            <i className="pi pi-file-edit" />
          </div>
          <div>
            <div className="text-xs font-semibold uppercase text-500 mb-1">
              {projectKey} / {formKey}
            </div>
            <div className="flex flex-wrap align-items-center gap-2">
              <h1 className="m-0 text-xl md:text-2xl font-bold text-900">
                {metadata?.title || metadata?.name || formKey}
              </h1>
              <Tag value="1D Sayfa Formu" severity="info" rounded />
              {isDirty && <Tag value="Kaydedilmemiş değişiklik" severity="warning" rounded />}
            </div>
          </div>
        </div>

        <div className="flex gap-2">
          {recordId && (
            <Button
              label="Ekler / Sürümler / İş Akışı"
              icon="pi pi-folder-open"
              severity="secondary"
              outlined
              size="small"
              onClick={() => setDrawerOpen(true)}
            />
          )}
          <Button
            icon="pi pi-refresh"
            severity="secondary"
            outlined
            size="small"
            onClick={() => void loadForm()}
          />
        </div>
      </div>

      <Card>
        {loading ? (
          <div className="py-4 px-2">
            <div className="text-xs text-500 mb-2">Form yükleniyor...</div>
            <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
          </div>
        ) : (
          <form onSubmit={handleSave} className="flex flex-column gap-4">
            <div className="grid">
              {visibleFields.map((field) => (
                <div key={field.key} className="col-12 md:col-6 flex flex-column gap-1">
                  <label htmlFor={`fld_${field.key}`} className="font-medium text-sm text-800">
                    {field.name || field.shortName || field.key}
                    {field.required ? <span className="text-red-500"> *</span> : null}
                  </label>
                  <DynamicFieldInput
                    projectKey={projectKey}
                    formKey={formKey}
                    field={field}
                    value={draft[field.key] ?? ''}
                    displayLabel={displayLabels[field.key]}
                    onChange={(nextVal) =>
                      setDraft((prev) => ({ ...prev, [field.key]: nextVal }))
                    }
                  />
                </div>
              ))}
            </div>

            <div className="flex justify-content-end gap-2">
              {isDirty && (
                <Button
                  type="button"
                  label="Geri Al"
                  icon="pi pi-undo"
                  severity="secondary"
                  outlined
                  onClick={() => setDraft(initialDraft)}
                />
              )}
              <Button
                type="submit"
                label={recordId ? 'Güncelle' : 'Kaydet'}
                icon="pi pi-check"
                loading={saving}
              />
            </div>
          </form>
        )}
      </Card>

      <RecordDetailDrawer
        visible={drawerOpen}
        onHide={() => setDrawerOpen(false)}
        projectKey={projectKey}
        formKey={formKey}
        recordId={recordId}
      />
    </div>
  );
};
