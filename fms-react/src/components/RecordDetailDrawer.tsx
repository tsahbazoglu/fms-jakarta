import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Sidebar } from 'primereact/sidebar';
import { TabView, TabPanel } from 'primereact/tabview';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { InputText } from 'primereact/inputtext';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { AttachmentItemDto } from '../api/types';

interface Props {
  visible: boolean;
  onHide: () => void;
  projectKey: string;
  formKey: string;
  recordId: string | null;
}

export const RecordDetailDrawer: React.FC<Props> = ({
  visible,
  onHide,
  projectKey,
  formKey,
  recordId,
}) => {
  const toast = useRef<Toast>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const [attachments, setAttachments] = useState<AttachmentItemDto[]>([]);
  const [versions, setVersions] = useState<Record<string, unknown>[]>([]);
  const [workflowHistory, setWorkflowHistory] = useState<Record<string, unknown>[]>([]);
  const [loading, setLoading] = useState(false);

  const [targetState, setTargetState] = useState('');
  const [comment, setComment] = useState('');

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadAll = useCallback(async () => {
    if (!visible || !recordId) return;
    setLoading(true);
    try {
      const [attRes, verRes, wfRes] = await Promise.allSettled([
        fmsApi.listAttachments(projectKey, formKey, recordId),
        fmsApi.listVersions(projectKey, formKey, recordId),
        fmsApi.getWorkflowHistory(projectKey, formKey, recordId),
      ]);

      if (attRes.status === 'fulfilled') {
        setAttachments(attRes.value.attachments || attRes.value.items || []);
      } else {
        setAttachments([]);
      }
      if (verRes.status === 'fulfilled') {
        setVersions(verRes.value.versions || verRes.value.items || []);
      } else {
        setVersions([]);
      }
      if (wfRes.status === 'fulfilled') {
        setWorkflowHistory(wfRes.value.history || wfRes.value.steps || []);
      } else {
        setWorkflowHistory([]);
      }
    } finally {
      setLoading(false);
    }
  }, [visible, projectKey, formKey, recordId]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const handleUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file || !recordId) return;
    try {
      await fmsApi.uploadAttachment(projectKey, formKey, recordId, file);
      toast.current?.show({ severity: 'success', summary: 'Yüklendi', detail: `${file.name} eklendi.`, life: 3000 });
      await loadAll();
    } catch (err) {
      showError(err, 'Dosya yükleme sırasında bir hata oluştu.');
    } finally {
      e.target.value = '';
    }
  };

  const handleDeleteAttachment = async (att: AttachmentItemDto) => {
    const fileId = att.fileId || att.id;
    if (!fileId || !recordId) return;
    try {
      await fmsApi.deleteAttachment(projectKey, formKey, recordId, fileId);
      toast.current?.show({ severity: 'info', summary: 'Silindi', detail: 'Ek dosya silindi.', life: 3000 });
      await loadAll();
    } catch (err) {
      showError(err, 'Ek dosya silinirken bir hata oluştu.');
    }
  };

  const handleWorkflowTransition = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!recordId || !targetState.trim()) return;
    try {
      await fmsApi.transitionWorkflow(projectKey, formKey, recordId, {
        targetState: targetState.trim(),
        comment: comment.trim() || undefined,
      });
      setTargetState('');
      setComment('');
      toast.current?.show({ severity: 'success', summary: 'Güncellendi', detail: 'İş akışı durumu güncellendi.', life: 3000 });
      await loadAll();
    } catch (err) {
      showError(err, 'İş akışı geçişi sırasında bir hata oluştu.');
    }
  };

  return (
    <Sidebar
      visible={visible}
      position="right"
      onHide={onHide}
      style={{ width: '42rem', maxWidth: '95vw' }}
      header={`Kayıt Detayları (${recordId || ''})`}
    >
      <Toast ref={toast} />

      <TabView>
        <TabPanel header={`Ekler (${attachments.length})`} leftIcon="pi pi-paperclip mr-2">
          <div className="mb-3 flex justify-content-between align-items-center">
            <input
              ref={fileInputRef}
              type="file"
              style={{ display: 'none' }}
              onChange={(e) => void handleUpload(e)}
            />
            <Button
              label="Dosya Yükle"
              icon="pi pi-upload"
              size="small"
              onClick={() => fileInputRef.current?.click()}
            />
            <Button
              icon="pi pi-refresh"
              rounded
              text
              size="small"
              onClick={() => void loadAll()}
            />
          </div>

          <DataTable
            value={attachments}
            loading={loading}
            size="small"
            emptyMessage="Ek dosya bulunamadı."
          >
            <Column field="filename" header="Dosya Adı" />
            <Column field="length" header="Boyut" style={{ width: '6rem' }} />
            <Column
              header="İşlem"
              style={{ width: '7rem' }}
              body={(att: AttachmentItemDto) => {
                const fileId = att.fileId || att.id || '';
                return (
                  <div className="flex gap-1">
                    {fileId && recordId && (
                      <a
                        href={fmsApi.attachmentDownloadUrl(projectKey, formKey, recordId, fileId)}
                        target="_blank"
                        rel="noreferrer"
                      >
                        <Button icon="pi pi-download" rounded text size="small" />
                      </a>
                    )}
                    <Button
                      icon="pi pi-trash"
                      rounded
                      text
                      severity="danger"
                      size="small"
                      onClick={() => void handleDeleteAttachment(att)}
                    />
                  </div>
                );
              }}
            />
          </DataTable>
        </TabPanel>

        <TabPanel header={`Sürümler (${versions.length})`} leftIcon="pi pi-history mr-2">
          <DataTable
            value={versions}
            loading={loading}
            size="small"
            emptyMessage="Sürüm geçmişi bulunamadı."
          >
            <Column
              header="Sürüm"
              body={(row: Record<string, unknown>, opts) =>
                String(row.version ?? row.versionNo ?? opts.rowIndex + 1)
              }
            />
            <Column
              header="Tarih"
              body={(row: Record<string, unknown>) =>
                String(row.updatedAt ?? row.createdAt ?? row.date ?? '-')
              }
            />
            <Column
              header="Kullanıcı"
              body={(row: Record<string, unknown>) =>
                String(row.updatedBy ?? row.username ?? '-')
              }
            />
          </DataTable>
        </TabPanel>

        <TabPanel header={`İş Akışı (${workflowHistory.length})`} leftIcon="pi pi-sitemap mr-2">
          <form onSubmit={handleWorkflowTransition} className="flex flex-column gap-2 mb-3">
            <InputText
              value={targetState}
              onChange={(e) => setTargetState(e.target.value)}
              placeholder="Hedef durum (ör. APPROVED, SUBMITTED)"
            />
            <InputText
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              placeholder="Açıklama (isteğe bağlı)"
            />
            <div className="flex justify-content-end">
              <Button
                type="submit"
                label="Durumu Güncelle"
                icon="pi pi-arrow-right"
                size="small"
                disabled={!targetState.trim()}
              />
            </div>
          </form>

          <DataTable
            value={workflowHistory}
            loading={loading}
            size="small"
            emptyMessage="İş akışı geçmişi bulunamadı."
          >
            <Column
              header="Durum"
              body={(row: Record<string, unknown>) =>
                String(row.state ?? row.status ?? row.targetState ?? '-')
              }
            />
            <Column
              header="Kullanıcı"
              body={(row: Record<string, unknown>) =>
                String(row.user ?? row.username ?? '-')
              }
            />
            <Column
              header="Not"
              body={(row: Record<string, unknown>) =>
                String(row.comment ?? row.note ?? '-')
              }
            />
          </DataTable>
        </TabPanel>
      </TabView>
    </Sidebar>
  );
};
