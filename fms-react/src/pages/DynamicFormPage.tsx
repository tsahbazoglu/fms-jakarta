import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { InputText } from 'primereact/inputtext';
import { ProgressBar } from 'primereact/progressbar';
import { Tag } from 'primereact/tag';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, FormFieldDto } from '../api/types';
import { RecordDetailDrawer } from '../components/RecordDetailDrawer';
import { FormBulkActionsDialog } from '../components/FormBulkActionsDialog';
import { DynamicFieldInput } from '../components/DynamicFieldInput';
import { resolveFormRoute } from '../utils/formRouting';

export const DynamicFormPage: React.FC = () => {
  const { projectKey = '', formKey = '' } = useParams();
  const navigate = useNavigate();
  const toast = useRef<Toast>(null);

  const [metadata, setMetadata] = useState<FormDefinitionDto | null>(null);
  const [records, setRecords] = useState<Record<string, unknown>[]>([]);
  const [totalRecords, setTotalRecords] = useState(0);
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState(20);
  const [loading, setLoading] = useState(false);
  const [quickFilter, setQuickFilter] = useState('');

  const [dialogVisible, setDialogVisible] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [draftLabels, setDraftLabels] = useState<Record<string, string>>({});
  const [detailRecordId, setDetailRecordId] = useState<string | null>(null);
  const [bulkVisible, setBulkVisible] = useState(false);

  const visibleFields: FormFieldDto[] = useMemo(
    () => (metadata?.fields || []).filter((f) => f.rendered !== false),
    [metadata]
  );

  const displayedRecords = useMemo(() => {
    const q = quickFilter.trim().toLowerCase();
    if (!q) return records;
    return records.filter((row) =>
      Object.values(row).some((v) => v != null && String(v).toLowerCase().includes(q))
    );
  }, [records, quickFilter]);

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadData = useCallback(
    async (targetPage: number, targetRows: number) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const [metaRes, pagedRes] = await Promise.allSettled([
          fmsApi.getFormMetadata(projectKey, formKey),
          fmsApi.listFormRecords(projectKey, formKey, targetPage, targetRows),
        ]);
        if (metaRes.status === 'fulfilled') {
          const meta = metaRes.value;
          const expectedRoute = resolveFormRoute(projectKey, formKey, meta.dimension, meta.formType);
          const currentRoute = `/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
          if (expectedRoute !== currentRoute) {
            navigate(expectedRoute, { replace: true });
            return;
          }
          setMetadata(meta);
        } else {
          setMetadata(null);
          showError(metaRes.reason, 'Form tanımı yüklenirken bir hata oluştu.');
        }
        if (pagedRes.status === 'fulfilled') {
          setRecords(pagedRes.value.items || []);
          setTotalRecords(pagedRes.value.total || 0);
        } else {
          setRecords([]);
          setTotalRecords(0);
          showError(pagedRes.reason, 'Form verileri yüklenirken bir hata oluştu.');
        }
      } finally {
        setLoading(false);
      }
    },
    [projectKey, formKey]
  );

  useEffect(() => {
    setPage(0);
    setQuickFilter('');
    void loadData(0, rows);
  }, [projectKey, formKey, rows, loadData]);

  const openNew = () => {
    setEditingId(null);
    setDraft({});
    setDraftLabels({});
    setDialogVisible(true);
  };

  const openEdit = (row: Record<string, unknown>) => {
    const id = String(row._id ?? row.id ?? '');
    setEditingId(id || null);
    const nextDraft: Record<string, string> = {};
    const nextLabels: Record<string, string> = {};
    for (const f of visibleFields) {
      const val = row[f.key];
      nextDraft[f.key] = val != null ? String(val) : '';
      const lbl = row[`${f.key}_label`];
      if (lbl != null) nextLabels[f.key] = String(lbl);
    }
    setDraft(nextDraft);
    setDraftLabels(nextLabels);
    setDialogVisible(true);
  };

  const saveRecord = async () => {
    try {
      if (editingId) {
        await fmsApi.updateFormRecord(projectKey, formKey, editingId, draft);
        toast.current?.show({ severity: 'success', summary: 'Güncellendi', detail: 'Kayıt güncellendi.', life: 3000 });
      } else {
        await fmsApi.createFormRecord(projectKey, formKey, draft);
        toast.current?.show({ severity: 'success', summary: 'Oluşturuldu', detail: 'Yeni kayıt eklendi.', life: 3000 });
      }
      setDialogVisible(false);
      await loadData(page, rows);
    } catch (err) {
      showError(err, 'Kaydetme işlemi sırasında bir hata oluştu.');
    }
  };

  const deleteRecord = async (row: Record<string, unknown>) => {
    const id = String(row._id ?? row.id ?? '');
    if (!id) return;
    try {
      await fmsApi.deleteFormRecord(projectKey, formKey, id);
      toast.current?.show({ severity: 'info', summary: 'Silindi', detail: 'Kayıt silindi.', life: 3000 });
      await loadData(page, rows);
    } catch (err) {
      showError(err, 'Silme işlemi sırasında bir hata oluştu.');
    }
  };

  return (
    <div className="flex flex-column gap-3">
      <Toast ref={toast} />

      <div className="flex flex-wrap align-items-center justify-content-between gap-3">
        <div>
          <div className="text-xs font-semibold uppercase text-500 mb-1">
            {projectKey} / {formKey}
          </div>
          <div className="flex align-items-center gap-2">
            <h1 className="m-0 text-2xl font-bold text-900">
              {metadata?.title || metadata?.name || formKey}
            </h1>
            <Tag value={`${totalRecords} kayıt`} severity="info" rounded />
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          <Button label="Yeni Kayıt" icon="pi pi-plus" size="small" onClick={openNew} />
          <Button
            label="Toplu İşlemler"
            icon="pi pi-bolt"
            severity="secondary"
            outlined
            size="small"
            onClick={() => setBulkVisible(true)}
          />
          <Button
            label="Pivot"
            icon="pi pi-th-large"
            severity="secondary"
            outlined
            size="small"
            onClick={() =>
              navigate(`/pivot/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`)
            }
          />
          <Button
            icon="pi pi-refresh"
            severity="secondary"
            outlined
            size="small"
            tooltip="Yenile"
            onClick={() => void loadData(page, rows)}
          />
        </div>
      </div>

      <Card>
        <div className="mb-3 flex justify-content-between align-items-center flex-wrap gap-2">
          <span className="p-input-icon-left w-full md:w-22rem">
            <i className="pi pi-search" />
            <InputText
              value={quickFilter}
              onChange={(e) => setQuickFilter(e.target.value)}
              placeholder="Sayfadaki kayıtlarda ara..."
              className="w-full p-inputtext-sm"
            />
          </span>
          <span className="text-xs text-500">
            Sayfa {page + 1} • {rows} kayıt / sayfa
          </span>
        </div>

        {loading && (
          <div className="mb-2">
            <div className="text-xs font-medium text-primary mb-1">Veriler yükleniyor, lütfen bekleyiniz...</div>
            <ProgressBar mode="indeterminate" style={{ height: '5px' }} />
          </div>
        )}

        <DataTable
          value={displayedRecords}
          lazy
          paginator
          first={page * rows}
          rows={rows}
          rowsPerPageOptions={[10, 20, 50]}
          totalRecords={totalRecords}
          style={{
            opacity: loading ? 0.5 : 1,
            pointerEvents: loading ? 'none' : 'auto',
            transition: 'opacity 0.15s ease',
          }}
          size="small"
          stripedRows
          emptyMessage="Bu formda henüz kayıt bulunmuyor."
          onPage={(e) => {
            const nextPage = e.page ?? 0;
            const nextRows = e.rows ?? rows;
            setPage(nextPage);
            setRows(nextRows);
            void loadData(nextPage, nextRows);
          }}
        >
          {visibleFields.slice(0, 8).map((field) => (
            <Column
              key={field.key}
              field={field.key}
              header={field.shortName || field.name || field.key}
              body={(row: Record<string, unknown>) => {
                const display = row[`${field.key}_label`] ?? row[field.key];
                return display != null ? String(display) : '';
              }}
            />
          ))}
          <Column
            header="İşlemler"
            style={{ width: '9.5rem' }}
            body={(row: Record<string, unknown>) => {
              const id = String(row._id ?? row.id ?? '');
              return (
                <div className="flex gap-1">
                  <Button
                    icon="pi pi-folder-open"
                    rounded
                    text
                    size="small"
                    tooltip="Ekler / Sürümler / İş Akışı"
                    disabled={!id}
                    onClick={() => setDetailRecordId(id)}
                  />
                  <Button
                    icon="pi pi-pencil"
                    rounded
                    text
                    size="small"
                    tooltip="Düzenle"
                    onClick={() => openEdit(row)}
                  />
                  <Button
                    icon="pi pi-trash"
                    rounded
                    text
                    severity="danger"
                    size="small"
                    tooltip="Sil"
                    onClick={() => void deleteRecord(row)}
                  />
                </div>
              );
            }}
          />
        </DataTable>
      </Card>

      <RecordDetailDrawer
        visible={detailRecordId !== null}
        onHide={() => setDetailRecordId(null)}
        projectKey={projectKey}
        formKey={formKey}
        recordId={detailRecordId}
      />

      <FormBulkActionsDialog
        visible={bulkVisible}
        onHide={() => setBulkVisible(false)}
        projectKey={projectKey}
        formKey={formKey}
        onDataChanged={() => void loadData(page, rows)}
      />

      <Dialog
        header={editingId ? 'Kaydı Düzenle' : 'Yeni Kayıt'}
        visible={dialogVisible}
        style={{ width: '44rem', maxWidth: '95vw' }}
        onHide={() => setDialogVisible(false)}
        footer={
          <div className="flex justify-content-end gap-2">
            <Button
              label="İptal"
              icon="pi pi-times"
              severity="secondary"
              outlined
              onClick={() => setDialogVisible(false)}
            />
            <Button label="Kaydet" icon="pi pi-check" onClick={() => void saveRecord()} />
          </div>
        }
      >
        <div className="grid pt-2">
          {visibleFields.map((field) => (
            <div key={field.key} className="col-12 md:col-6 flex flex-column gap-1">
              <label htmlFor={`fld_${field.key}`} className="font-medium text-sm text-800">
                {field.name || field.key}
                {field.required ? <span className="text-red-500"> *</span> : null}
              </label>
              <DynamicFieldInput
                projectKey={projectKey}
                formKey={formKey}
                field={field}
                value={draft[field.key] ?? ''}
                displayLabel={draftLabels[field.key]}
                onChange={(nextVal) => setDraft((prev) => ({ ...prev, [field.key]: nextVal }))}
              />
            </div>
          ))}
        </div>
      </Dialog>
    </div>
  );
};
