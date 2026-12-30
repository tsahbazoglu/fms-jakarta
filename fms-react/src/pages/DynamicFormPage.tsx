import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { ConfirmDialog, confirmDialog } from 'primereact/confirmdialog';
import { InputText } from 'primereact/inputtext';
import { MultiSelect } from 'primereact/multiselect';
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
import { containsFmsHtml, sanitizeFmsHtml } from '../utils/richText';

export const DynamicFormPage: React.FC = () => {
  const { projectKey = '', formKey = '' } = useParams();
  const [searchParams] = useSearchParams();
  const forceTableView = searchParams.get('view') === 'table';
  const navigate = useNavigate();
  const toast = useRef<Toast>(null);

  const [metadata, setMetadata] = useState<FormDefinitionDto | null>(null);
  const [records, setRecords] = useState<Record<string, unknown>[]>([]);
  const [totalRecords, setTotalRecords] = useState(0);
  const [page, setPage] = useState(0);
  const [rows, setRows] = useState(20);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [quickFilter, setQuickFilter] = useState('');
  const [selectedColumnKeys, setSelectedColumnKeys] = useState<string[]>([]);

  const [viewMode, setViewMode] = useState<'list' | 'create' | 'edit'>('list');
  const [editingId, setEditingId] = useState<string | null>(null);
  const [draft, setDraft] = useState<Record<string, string>>({});
  const [draftLabels, setDraftLabels] = useState<Record<string, string>>({});
  const [detailRecordId, setDetailRecordId] = useState<string | null>(null);
  const [bulkVisible, setBulkVisible] = useState(false);

  const visibleFields: FormFieldDto[] = useMemo(
    () => (metadata?.fields || []).filter((f) => f.rendered !== false),
    [metadata]
  );

  const activeColumns: FormFieldDto[] = useMemo(() => {
    if (selectedColumnKeys.length === 0) {
      return visibleFields.slice(0, 8);
    }
    const keySet = new Set(selectedColumnKeys);
    return visibleFields.filter((f) => keySet.has(f.key));
  }, [visibleFields, selectedColumnKeys]);

  const columnOptions = useMemo(
    () =>
      visibleFields.map((f) => ({
        label: f.shortName || f.name || f.key,
        value: f.key,
      })),
    [visibleFields]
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

  const loadRecords = useCallback(
    async (targetPage: number, targetRows: number) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const pagedRes = await fmsApi.listFormRecords(projectKey, formKey, targetPage, targetRows);
        setRecords(pagedRes.items || []);
        setTotalRecords(pagedRes.total || 0);
      } catch (err) {
        setRecords([]);
        setTotalRecords(0);
        showError(err, 'Form verileri yüklenirken bir hata oluştu.');
      } finally {
        setLoading(false);
      }
    },
    [projectKey, formKey]
  );

  const loadInitialForm = useCallback(
    async (targetRows: number) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const [metaRes, pagedRes] = await Promise.allSettled([
          fmsApi.getFormMetadata(projectKey, formKey),
          fmsApi.listFormRecords(projectKey, formKey, 0, targetRows),
        ]);
        if (metaRes.status === 'fulfilled') {
          const meta = metaRes.value;
          const expectedRoute = resolveFormRoute(projectKey, formKey, meta.dimension, meta.formType);
          const currentRoute = `/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
          if (!forceTableView && expectedRoute !== currentRoute) {
            navigate(expectedRoute, { replace: true });
            return;
          }
          setMetadata(meta);
          const initialCols = (meta.fields || [])
            .filter((f) => f.rendered !== false)
            .slice(0, 8)
            .map((f) => f.key);
          setSelectedColumnKeys(initialCols);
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
    [projectKey, formKey, forceTableView, navigate]
  );

  useEffect(() => {
    setPage(0);
    setQuickFilter('');
    setViewMode('list');
    setEditingId(null);
    void loadInitialForm(rows);
  }, [projectKey, formKey, loadInitialForm]);

  const openNew = () => {
    setEditingId(null);
    setDraft({});
    setDraftLabels({});
    setViewMode('create');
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
    setViewMode('edit');
  };

  const cancelEdit = () => {
    setViewMode('list');
    setEditingId(null);
  };

  const saveRecord = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    const missingRequired = visibleFields.filter(
      (f) => f.required && (!draft[f.key] || String(draft[f.key]).trim() === '')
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
      if (editingId) {
        await fmsApi.updateFormRecord(projectKey, formKey, editingId, draft);
        toast.current?.show({ severity: 'success', summary: 'Güncellendi', detail: 'Kayıt güncellendi.', life: 3000 });
      } else {
        await fmsApi.createFormRecord(projectKey, formKey, draft);
        toast.current?.show({ severity: 'success', summary: 'Oluşturuldu', detail: 'Yeni kayıt eklendi.', life: 3000 });
      }
      setViewMode('list');
      setEditingId(null);
      await loadRecords(page, rows);
    } catch (err) {
      showError(err, 'Kaydetme işlemi sırasında bir hata oluştu.');
    } finally {
      setSaving(false);
    }
  };

  const confirmDeleteRecord = (row: Record<string, unknown>) => {
    const id = String(row._id ?? row.id ?? '');
    if (!id) return;
    confirmDialog({
      message: 'Bu kaydı silmek istediğinizden emin misiniz?',
      header: 'Silme Onayı',
      icon: 'pi pi-exclamation-triangle',
      acceptLabel: 'Evet, Sil',
      rejectLabel: 'Vazgeç',
      acceptClassName: 'p-button-danger',
      accept: async () => {
        try {
          await fmsApi.deleteFormRecord(projectKey, formKey, id);
          toast.current?.show({ severity: 'info', summary: 'Silindi', detail: 'Kayıt silindi.', life: 3000 });
          await loadRecords(page, rows);
        } catch (err) {
          showError(err, 'Silme işlemi sırasında bir hata oluştu.');
        }
      },
    });
  };

  const isEditorOpen = viewMode === 'create' || viewMode === 'edit';

  return (
    <div className="flex flex-column gap-3">
      <Toast ref={toast} />
      <ConfirmDialog />

      <div className="fms-page-header">
        <div className="flex align-items-center gap-3">
          <div className="fms-page-header-icon">
            <i className={isEditorOpen ? 'pi pi-pencil' : 'pi pi-table'} />
          </div>
          <div>
            <div className="text-xs font-semibold uppercase text-500 mb-1">
              {projectKey} / {formKey}
            </div>
            <div className="flex flex-wrap align-items-center gap-2">
              <h1 className="m-0 text-xl md:text-2xl font-bold text-900">
                {metadata?.title || metadata?.name || formKey}
              </h1>
              {!isEditorOpen ? (
                <Tag value={`${totalRecords} kayıt`} severity="info" rounded />
              ) : (
                <Tag
                  value={viewMode === 'edit' ? 'Kayıt Düzenleme' : 'Yeni Kayıt'}
                  severity={viewMode === 'edit' ? 'warning' : 'success'}
                  rounded
                />
              )}
            </div>
          </div>
        </div>

        {!isEditorOpen ? (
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
              onClick={() => void loadRecords(page, rows)}
            />
          </div>
        ) : (
          <div className="flex flex-wrap gap-2">
            <Button
              label="Listeye Dön"
              icon="pi pi-arrow-left"
              severity="secondary"
              outlined
              size="small"
              onClick={cancelEdit}
            />
            {editingId && (
              <Button
                label="Ekler / Sürümler / İş Akışı"
                icon="pi pi-folder-open"
                severity="secondary"
                outlined
                size="small"
                onClick={() => setDetailRecordId(editingId)}
              />
            )}
            <Button
              label={viewMode === 'edit' ? 'Güncelle' : 'Kaydet'}
              icon="pi pi-check"
              size="small"
              loading={saving}
              onClick={() => void saveRecord()}
            />
          </div>
        )}
      </div>

      {isEditorOpen ? (
        <Card
          title={viewMode === 'edit' ? 'Kaydı Düzenle' : 'Yeni Kayıt Oluştur'}
          subTitle="Değişiklikleri tamamlayıp Kaydet butonuna tıklayınız."
        >
          <form onSubmit={(e) => void saveRecord(e)} className="flex flex-column gap-4">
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
                    displayLabel={draftLabels[field.key]}
                    onChange={(nextVal) => setDraft((prev) => ({ ...prev, [field.key]: nextVal }))}
                  />
                </div>
              ))}
            </div>

            <div className="flex justify-content-end gap-2 pt-3 border-top-1 surface-border">
              <Button
                type="button"
                label="İptal"
                icon="pi pi-times"
                severity="secondary"
                outlined
                onClick={cancelEdit}
              />
              <Button
                type="submit"
                label={viewMode === 'edit' ? 'Güncelle' : 'Kaydet'}
                icon="pi pi-check"
                loading={saving}
              />
            </div>
          </form>
        </Card>
      ) : (
        <Card>
          <div className="mb-3 flex justify-content-between align-items-center flex-wrap gap-2">
            <div className="flex align-items-center flex-wrap gap-2">
              <span className="p-input-icon-left w-full md:w-20rem">
                <i className="pi pi-search" />
                <InputText
                  value={quickFilter}
                  onChange={(e) => setQuickFilter(e.target.value)}
                  placeholder="Sayfadaki kayıtlarda ara..."
                  className="w-full p-inputtext-sm"
                />
              </span>
              {columnOptions.length > 0 && (
                <MultiSelect
                  value={selectedColumnKeys}
                  options={columnOptions}
                  onChange={(e) => setSelectedColumnKeys(e.value as string[])}
                  placeholder="Sütunları seç"
                  maxSelectedLabels={2}
                  selectedItemsLabel="{0} sütun seçili"
                  className="p-inputtext-sm"
                  style={{ minWidth: '13rem', maxWidth: '18rem' }}
                />
              )}
            </div>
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
            scrollable
            resizableColumns
            columnResizeMode="expand"
            emptyMessage="Bu formda henüz kayıt bulunmuyor."
            onPage={(e) => {
              const nextPage = e.page ?? 0;
              const nextRows = e.rows ?? rows;
              setPage(nextPage);
              setRows(nextRows);
              void loadRecords(nextPage, nextRows);
            }}
          >
            {activeColumns.map((field) => (
              <Column
                key={field.key}
                field={field.key}
                header={field.shortName || field.name || field.key}
                style={{ minWidth: '9rem' }}
                body={(row: Record<string, unknown>) => {
                  const display = row[`${field.key}_label`] ?? row[field.key];
                  if (display == null) return '';
                  const text = String(display);
                  if (containsFmsHtml(text)) {
                    return (
                      <div
                        className="line-height-2"
                        dangerouslySetInnerHTML={{ __html: sanitizeFmsHtml(text) }}
                      />
                    );
                  }
                  return text;
                }}
              />
            ))}
            <Column
              header="İşlemler"
              frozen
              alignFrozen="right"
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
                      onClick={() => confirmDeleteRecord(row)}
                    />
                  </div>
                );
              }}
            />
          </DataTable>
        </Card>
      )}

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
        onDataChanged={() => void loadRecords(page, rows)}
      />
    </div>
  );
};
