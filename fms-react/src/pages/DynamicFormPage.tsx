import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { InputText } from 'primereact/inputtext';
import { Toast } from 'primereact/toast';
import { Toolbar } from 'primereact/toolbar';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, FormFieldDto } from '../api/types';
import { RecordDetailDrawer } from '../components/RecordDetailDrawer';
import { FormBulkActionsDialog } from '../components/FormBulkActionsDialog';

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

  const [dialogVisible, setDialogVisible] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [detailRecordId, setDetailRecordId] = useState<string | null>(null);
  const [bulkVisible, setBulkVisible] = useState(false);

  const visibleFields: FormFieldDto[] = (metadata?.fields || []).filter(
    (f) => f.rendered !== false
  );

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadData = useCallback(
    async (targetPage: number, targetRows: number) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const [meta, paged] = await Promise.all([
          fmsApi.getFormMetadata(projectKey, formKey),
          fmsApi.listFormRecords(projectKey, formKey, targetPage, targetRows),
        ]);
        setMetadata(meta);
        setRecords(paged.items || []);
        setTotalRecords(paged.total || 0);
      } catch (err) {
        showError(err, 'Form verileri yüklenirken bir hata oluştu.');
      } finally {
        setLoading(false);
      }
    },
    [projectKey, formKey]
  );

  useEffect(() => {
    setPage(0);
    void loadData(0, rows);
  }, [projectKey, formKey, rows, loadData]);

  const openNew = () => {
    setEditingId(null);
    setDraft({});
    setDialogVisible(true);
  };

  const openEdit = (row: Record<string, unknown>) => {
    const id = String(row._id ?? row.id ?? '');
    setEditingId(id || null);
    const nextDraft: Record<string, string> = {};
    for (const f of visibleFields) {
      const val = row[f.key];
      nextDraft[f.key] = val != null ? String(val) : '';
    }
    setDraft(nextDraft);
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
    <Card title={metadata?.title || metadata?.name || formKey} subTitle={`${projectKey} / ${formKey}`}>
      <Toast ref={toast} />

      <Toolbar
        className="mb-3"
        start={
          <div className="flex gap-2">
            <Button label="Yeni Kayıt" icon="pi pi-plus" size="small" onClick={openNew} />
            <Button
              label="Toplu İşlemler"
              icon="pi pi-bolt"
              severity="secondary"
              outlined
              size="small"
              onClick={() => setBulkVisible(true)}
            />
          </div>
        }
        end={
          <div className="flex gap-2">
            <Button
              label="Pivot Görünümü"
              icon="pi pi-th-large"
              severity="secondary"
              outlined
              size="small"
              onClick={() =>
                navigate(`/pivot/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`)
              }
            />
            <Button
              label="Yenile"
              icon="pi pi-refresh"
              severity="secondary"
              outlined
              size="small"
              onClick={() => void loadData(page, rows)}
            />
          </div>
        }
      />

      <DataTable
        value={records}
        lazy
        paginator
        first={page * rows}
        rows={rows}
        totalRecords={totalRecords}
        loading={loading}
        size="small"
        stripedRows
        emptyMessage="Kayıt bulunamadı."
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
              const val = row[field.key];
              return val != null ? String(val) : '';
            }}
          />
        ))}
        <Column
          header="İşlemler"
          style={{ width: '11rem' }}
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
                <Button icon="pi pi-pencil" rounded text size="small" onClick={() => openEdit(row)} />
                <Button
                  icon="pi pi-trash"
                  rounded
                  text
                  severity="danger"
                  size="small"
                  onClick={() => void deleteRecord(row)}
                />
              </div>
            );
          }}
        />
      </DataTable>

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
        style={{ width: '36rem' }}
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
        <div className="flex flex-column gap-3 pt-2">
          {visibleFields.map((field) => (
            <div key={field.key} className="flex flex-column gap-1">
              <label htmlFor={`fld_${field.key}`} className="font-medium text-800">
                {field.name || field.key}
                {field.required ? ' *' : ''}
              </label>
              <InputText
                id={`fld_${field.key}`}
                value={draft[field.key] ?? ''}
                disabled={Boolean(field.readOnly)}
                onChange={(e) => setDraft((prev) => ({ ...prev, [field.key]: e.target.value }))}
              />
            </div>
          ))}
        </div>
      </Dialog>
    </Card>
  );
};
