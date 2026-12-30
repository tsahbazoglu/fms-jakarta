import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { Button } from 'primereact/button';
import { Checkbox } from 'primereact/checkbox';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { ProgressBar } from 'primereact/progressbar';
import { Tag } from 'primereact/tag';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, FormFieldDto, FreeFormLicenseRow } from '../api/types';
import { DynamicFieldInput } from '../components/DynamicFieldInput';
import { RecordDetailDrawer } from '../components/RecordDetailDrawer';

/**
 * Free-Design Form view (e.g. "05 : Faaliyet Yetki/İzin Belgesi Bildirimi"),
 * matching JSF {@code free-form-content-for-user.xhtml} & {@code FreeDesigner}.
 * Displays the common form fields above the "İzin Verilen Yatırım Hizmet ve Faaliyetleri" license matrix.
 */
export const FreeDesignFormPage: React.FC = () => {
  const { projectKey = '', formKey = '' } = useParams();
  const toast = useRef<Toast>(null);

  const [metadata, setMetadata] = useState<FormDefinitionDto | null>(null);
  const [recordId, setRecordId] = useState<string | null>(null);
  const [commonDraft, setCommonDraft] = useState<Record<string, string>>({});
  const [displayLabels, setDisplayLabels] = useState<Record<string, string>>({});
  const [licenses, setLicenses] = useState<FreeFormLicenseRow[]>([]);
  const [renderedInOut, setRenderedInOut] = useState(false);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);

  const visibleCommonFields: FormFieldDto[] = useMemo(
    () =>
      (metadata?.fields || []).filter(
        (f) => f.rendered !== false && f.key !== 'ekler'
      ),
    [metadata]
  );

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadForm = useCallback(async () => {
    if (!projectKey || !formKey) return;
    setLoading(true);
    try {
      const [metaRes, freeRes] = await Promise.allSettled([
        fmsApi.getFormMetadata(projectKey, formKey),
        fmsApi.getCurrentFreeFormRecord(projectKey, formKey),
      ]);

      if (metaRes.status === 'fulfilled') {
        setMetadata(metaRes.value);
      } else {
        setMetadata(null);
        showError(metaRes.reason, 'Form tanımı yüklenirken bir hata oluştu.');
      }

      if (freeRes.status === 'fulfilled') {
        const data = freeRes.value;
        setRecordId(data.id ?? null);
        setRenderedInOut(Boolean(data.renderedInOut));
        setLicenses(data.licenses || []);

        const nextDraft: Record<string, string> = {};
        const nextLabels: Record<string, string> = {};
        for (const [k, v] of Object.entries(data.common || {})) {
          if (k.endsWith('_label')) {
            nextLabels[k.slice(0, -6)] = v != null ? String(v) : '';
          } else {
            nextDraft[k] = v != null ? String(v) : '';
          }
        }
        setCommonDraft(nextDraft);
        setDisplayLabels(nextLabels);
      } else {
        setRecordId(null);
        setCommonDraft({});
        setDisplayLabels({});
        setLicenses([]);
        showError(freeRes.reason, 'Yetki belgesi verileri yüklenirken bir hata oluştu.');
      }
    } finally {
      setLoading(false);
    }
  }, [projectKey, formKey]);

  useEffect(() => {
    void loadForm();
  }, [loadForm]);

  const toggleLicenseFlag = (
    licenseCode: string,
    field: 'in' | 'out' | 'inout',
    checked: boolean
  ) => {
    // Preserve 8080 linked checkbox rule: F3000 <-> F3020
    const linkedMap: Record<string, string> = { F3000: 'F3020', F3020: 'F3000' };
    const linkedCode = field === 'inout' ? linkedMap[licenseCode] : undefined;

    setLicenses((prev) =>
      prev.map((row) => {
        if (row.licenseCode === licenseCode || (linkedCode && row.licenseCode === linkedCode)) {
          return { ...row, [field]: checked };
        }
        return row;
      })
    );
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      const commonPayload: Record<string, unknown> = {};
      for (const f of visibleCommonFields) {
        if (!f.readonly && !f.readOnly && commonDraft[f.key] !== undefined) {
          commonPayload[f.key] = commonDraft[f.key];
        }
      }
      const saved = await fmsApi.saveCurrentFreeFormRecord(projectKey, formKey, {
        common: commonPayload,
        licenses,
      });
      setRecordId(saved.id ?? null);
      setLicenses(saved.licenses || []);
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: 'Yetki belgesi bildirimi kaydedildi.',
        life: 3000,
      });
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
            <i className="pi pi-verified" />
          </div>
          <div>
            <div className="text-xs font-semibold uppercase text-500 mb-1">
              {projectKey} / {formKey}
            </div>
            <div className="flex flex-wrap align-items-center gap-2">
              <h1 className="m-0 text-xl md:text-2xl font-bold text-900">
                {metadata?.title || metadata?.name || formKey}
              </h1>
              <Tag value="Yetki / Serbest Form" severity="info" rounded />
              {!loading && licenses.length > 0 && (
                <Tag
                  value={
                    renderedInOut
                      ? `Aktif Yetki: ${licenses.filter((r) => Boolean(r.inout)).length}`
                      : `Yurt İçi: ${licenses.filter((r) => Boolean(r.in)).length} • Yurt Dışı: ${licenses.filter((r) => Boolean(r.out)).length}`
                  }
                  severity="success"
                  rounded
                />
              )}
            </div>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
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
            tooltip="Yenile"
            onClick={() => void loadForm()}
          />
          <Button
            label="Kaydet"
            icon="pi pi-check"
            size="small"
            loading={saving}
            onClick={(e) => void handleSave(e)}
          />
        </div>
      </div>

      {loading && (
        <Card>
          <div className="py-3 px-2">
            <div className="text-xs text-500 mb-2">Form yükleniyor...</div>
            <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
          </div>
        </Card>
      )}

      {!loading && (
        <form onSubmit={handleSave} className="flex flex-column gap-3">
          {visibleCommonFields.length > 0 && (
            <Card title="Genel Bilgiler">
              <div className="grid">
                {visibleCommonFields.map((field) => (
                  <div key={field.key} className="col-12 md:col-6 flex flex-column gap-1">
                    <label htmlFor={`fld_${field.key}`} className="font-medium text-sm text-800">
                      {field.name || field.shortName || field.key}
                      {field.required ? <span className="text-red-500"> *</span> : null}
                    </label>
                    <DynamicFieldInput
                      projectKey={projectKey}
                      formKey={formKey}
                      field={field}
                      value={commonDraft[field.key] ?? ''}
                      displayLabel={displayLabels[field.key]}
                      onChange={(nextVal) =>
                        setCommonDraft((prev) => ({ ...prev, [field.key]: nextVal }))
                      }
                    />
                  </div>
                ))}
              </div>
            </Card>
          )}

          <Card title="İzin Verilen Yatırım Hizmet ve Faaliyetleri">
            <DataTable
              value={licenses}
              size="small"
              rowClassName={(row: FreeFormLicenseRow) => {
                const isSection = !row.renderedIn && !row.renderedOut && !renderedInOut;
                if (isSection) return 'fms-license-section-row';
                if (row.in || row.out || row.inout) return 'fms-license-checked-row';
                return '';
              }}
              emptyMessage="Lisans tanımı bulunamadı."
            >
              <Column
                field="licenseName"
                header="Faaliyet / Hizmet"
                body={(row: FreeFormLicenseRow) => {
                  const isSection = !row.renderedIn && !row.renderedOut && !renderedInOut;
                  return (
                    <span
                      className={
                        isSection || (row.style && row.style.includes('bold'))
                          ? 'font-bold text-900'
                          : 'pl-3 text-800'
                      }
                    >
                      {row.licenseName}
                    </span>
                  );
                }}
              />

              {!renderedInOut && (
                <Column
                  header="Yurt İçinde"
                  headerClassName="text-center"
                  bodyClassName="text-center"
                  style={{ width: '9rem' }}
                  body={(row: FreeFormLicenseRow) =>
                    row.renderedIn ? (
                      <Checkbox
                        checked={Boolean(row.in)}
                        disabled={Boolean(row.readonlyIn)}
                        onChange={(e) =>
                          toggleLicenseFlag(row.licenseCode, 'in', Boolean(e.checked))
                        }
                      />
                    ) : null
                  }
                />
              )}

              {!renderedInOut && (
                <Column
                  header="Yurt Dışında"
                  headerClassName="text-center"
                  bodyClassName="text-center"
                  style={{ width: '9rem' }}
                  body={(row: FreeFormLicenseRow) =>
                    row.renderedOut ? (
                      <Checkbox
                        checked={Boolean(row.out)}
                        disabled={Boolean(row.readonlyOut)}
                        onChange={(e) =>
                          toggleLicenseFlag(row.licenseCode, 'out', Boolean(e.checked))
                        }
                      />
                    ) : null
                  }
                />
              )}

              {renderedInOut && (
                <Column
                  header="Durum"
                  headerClassName="text-center"
                  bodyClassName="text-center"
                  style={{ width: '8rem' }}
                  body={(row: FreeFormLicenseRow) => (
                    <Checkbox
                      checked={Boolean(row.inout)}
                      onChange={(e) =>
                        toggleLicenseFlag(row.licenseCode, 'inout', Boolean(e.checked))
                      }
                    />
                  )}
                />
              )}
            </DataTable>

            <div className="flex justify-content-end mt-4">
              <Button
                type="submit"
                label="Kaydet"
                icon="pi pi-check"
                loading={saving}
              />
            </div>
          </Card>
        </form>
      )}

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
