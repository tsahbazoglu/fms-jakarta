import React, { useEffect, useRef, useState } from 'react';
import { Dialog } from 'primereact/dialog';
import { TabView, TabPanel } from 'primereact/tabview';
import { Button } from 'primereact/button';
import { InputText } from 'primereact/inputtext';
import { InputTextarea } from 'primereact/inputtextarea';
import { Dropdown } from 'primereact/dropdown';
import { InputSwitch } from 'primereact/inputswitch';
import { Message } from 'primereact/message';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { EmailTypeOption } from '../api/types';

interface Props {
  visible: boolean;
  onHide: () => void;
  projectKey: string;
  formKey: string;
  onDataChanged: () => void;
}

const UPLOAD_MODES: Array<{ label: string; value: 'UPSERT' | 'INSERT' | 'UPDATE' }> = [
  { label: 'UPSERT (Ekle / Güncelle)', value: 'UPSERT' },
  { label: 'INSERT (Yalnızca Ekle)', value: 'INSERT' },
  { label: 'UPDATE (Yalnızca Güncelle)', value: 'UPDATE' },
];

export const FormBulkActionsDialog: React.FC<Props> = ({
  visible,
  onHide,
  projectKey,
  formKey,
  onDataChanged,
}) => {
  const toast = useRef<Toast>(null);

  // Bulk Upload state
  const [xlsxFile, setXlsxFile] = useState<File | null>(null);
  const [uploadMode, setUploadMode] = useState<'UPSERT' | 'INSERT' | 'UPDATE'>('UPSERT');
  const [matchKeys, setMatchKeys] = useState('');
  const [dryRun, setDryRun] = useState(true);
  const [uploadSummary, setUploadSummary] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);

  // Bulk Copy state
  const [periodDb, setPeriodDb] = useState('');
  const [periodCollection, setPeriodCollection] = useState('');
  const [loginFkField, setLoginFkField] = useState('member');
  const [sourcePeriod, setSourcePeriod] = useState('');
  const [targetPeriod, setTargetPeriod] = useState('');
  const [copySummary, setCopySummary] = useState<string | null>(null);
  const [copying, setCopying] = useState(false);

  // Email state
  const [emailTypes, setEmailTypes] = useState<EmailTypeOption[]>([]);
  const [selectedEmailType, setSelectedEmailType] = useState<string>('');
  const [emailTo, setEmailTo] = useState('');
  const [emailSubject, setEmailSubject] = useState('');
  const [emailContent, setEmailContent] = useState('');
  const [sendingEmail, setSendingEmail] = useState(false);

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  useEffect(() => {
    if (!visible) return;
    void fmsApi
      .listEmailTypes(projectKey, formKey)
      .then((types) => {
        setEmailTypes(types || []);
        if (types?.length > 0) {
          setSelectedEmailType(types[0].value);
        }
      })
      .catch(() => setEmailTypes([]));
  }, [visible, projectKey, formKey]);

  const handleUpload = async () => {
    if (!xlsxFile) return;
    setUploading(true);
    setUploadSummary(null);
    try {
      const res = await fmsApi.bulkUploadXlsx(
        projectKey,
        formKey,
        xlsxFile,
        uploadMode,
        matchKeys,
        dryRun
      );
      const summary = `${dryRun ? '[Önizleme] ' : ''}Toplam: ${res.totalRows ?? 0}, Eklenen: ${res.insertedCount ?? 0}, Güncellenen: ${res.updatedCount ?? 0}`;
      setUploadSummary(summary);
      toast.current?.show({ severity: 'success', summary: 'Tamamlandı', detail: summary, life: 4000 });
      if (!dryRun) {
        onDataChanged();
      }
    } catch (err) {
      showError(err, 'Toplu yükleme sırasında bir hata oluştu.');
    } finally {
      setUploading(false);
    }
  };

  const handleBulkCopy = async (e: React.FormEvent) => {
    e.preventDefault();
    setCopying(true);
    setCopySummary(null);
    try {
      const res = await fmsApi.bulkCopyPeriod(projectKey, formKey, {
        periodDb,
        periodCollection,
        loginFkField,
        sourcePeriod,
        targetPeriod,
      });
      setCopySummary(res.message);
      toast.current?.show({ severity: 'success', summary: 'Tamamlandı', detail: res.message, life: 4000 });
      if (res.copiedCount > 0) {
        onDataChanged();
      }
    } catch (err) {
      showError(err, 'Dönem kopyalama sırasında bir hata oluştu.');
    } finally {
      setCopying(false);
    }
  };

  const handlePreviewEmail = async () => {
    if (!selectedEmailType) return;
    try {
      const preview = await fmsApi.previewEmail(projectKey, formKey, selectedEmailType);
      setEmailTo(preview.to || '');
      setEmailSubject(preview.subject || '');
      setEmailContent(preview.content || '');
    } catch (err) {
      showError(err, 'E-posta önizlemesi oluşturulurken bir hata oluştu.');
    }
  };

  const handleSendEmail = async () => {
    if (!emailTo.trim() || !emailSubject.trim()) return;
    setSendingEmail(true);
    try {
      const res = await fmsApi.sendEmail(projectKey, formKey, {
        to: emailTo.trim(),
        subject: emailSubject.trim(),
        content: emailContent,
      });
      toast.current?.show({ severity: 'success', summary: 'Gönderildi', detail: res.message, life: 3500 });
    } catch (err) {
      showError(err, 'E-posta gönderimi sırasında bir hata oluştu.');
    } finally {
      setSendingEmail(false);
    }
  };

  return (
    <Dialog
      header={`Toplu İşlemler (${projectKey} / ${formKey})`}
      visible={visible}
      onHide={onHide}
      style={{ width: '44rem', maxWidth: '95vw' }}
    >
      <Toast ref={toast} />

      <TabView>
        <TabPanel header="Toplu Yükleme (XLSX)" leftIcon="pi pi-file-excel mr-2">
          <div className="flex flex-column gap-3">
            {uploadSummary && <Message severity="success" text={uploadSummary} />}

            <input
              type="file"
              accept=".xlsx"
              onChange={(e) => setXlsxFile(e.target.files?.[0] || null)}
            />

            <Dropdown
              value={uploadMode}
              options={UPLOAD_MODES}
              onChange={(e) => setUploadMode(e.value)}
              placeholder="Yükleme Modu"
            />

            <InputText
              value={matchKeys}
              onChange={(e) => setMatchKeys(e.target.value)}
              placeholder="Eşleştirme alanları (virgülle ayrılmış, ör. code,period)"
            />

            <div className="flex align-items-center gap-2">
              <InputSwitch checked={dryRun} onChange={(e) => setDryRun(Boolean(e.value))} />
              <span>Önizleme Modu (Dry Run — veritabanına yazmaz)</span>
            </div>

            <div className="flex justify-content-end">
              <Button
                label={dryRun ? 'Doğrula (Dry Run)' : 'Yükle'}
                icon="pi pi-upload"
                loading={uploading}
                disabled={!xlsxFile}
                onClick={() => void handleUpload()}
              />
            </div>
          </div>
        </TabPanel>

        <TabPanel header="Dönem Kopyalama" leftIcon="pi pi-copy mr-2">
          <form onSubmit={handleBulkCopy} className="flex flex-column gap-3">
            {copySummary && <Message severity="info" text={copySummary} />}

            <div className="grid">
              <div className="col-6">
                <InputText
                  className="w-full"
                  value={sourcePeriod}
                  onChange={(e) => setSourcePeriod(e.target.value)}
                  placeholder="Kaynak Dönem (ör. 202603)"
                />
              </div>
              <div className="col-6">
                <InputText
                  className="w-full"
                  value={targetPeriod}
                  onChange={(e) => setTargetPeriod(e.target.value)}
                  placeholder="Hedef Dönem (ör. 202606)"
                />
              </div>
            </div>

            <InputText
              value={periodDb}
              onChange={(e) => setPeriodDb(e.target.value)}
              placeholder="Dönem Veritabanı (periodDb)"
            />
            <InputText
              value={periodCollection}
              onChange={(e) => setPeriodCollection(e.target.value)}
              placeholder="Dönem Koleksiyonu (periodCollection)"
            />
            <InputText
              value={loginFkField}
              onChange={(e) => setLoginFkField(e.target.value)}
              placeholder="Üye FK Alanı (varsayılan: member)"
            />

            <div className="flex justify-content-end">
              <Button
                type="submit"
                label="Kopyala"
                icon="pi pi-copy"
                loading={copying}
                disabled={!sourcePeriod.trim() || !targetPeriod.trim()}
              />
            </div>
          </form>
        </TabPanel>

        <TabPanel header="E-posta Bildirimi" leftIcon="pi pi-envelope mr-2">
          <div className="flex flex-column gap-3">
            <div className="flex gap-2">
              <Dropdown
                className="flex-1"
                value={selectedEmailType}
                options={emailTypes}
                optionLabel="label"
                optionValue="value"
                onChange={(e) => setSelectedEmailType(e.value)}
                placeholder="Şablon türü seçin"
              />
              <Button
                label="Önizle"
                icon="pi pi-eye"
                severity="secondary"
                outlined
                disabled={!selectedEmailType}
                onClick={() => void handlePreviewEmail()}
              />
            </div>

            <InputText
              value={emailTo}
              onChange={(e) => setEmailTo(e.target.value)}
              placeholder="Alıcı (To)"
            />
            <InputText
              value={emailSubject}
              onChange={(e) => setEmailSubject(e.target.value)}
              placeholder="Konu"
            />
            <InputTextarea
              rows={5}
              value={emailContent}
              onChange={(e) => setEmailContent(e.target.value)}
              placeholder="E-posta içeriği"
            />

            <div className="flex justify-content-end">
              <Button
                label="Gönder"
                icon="pi pi-send"
                loading={sendingEmail}
                disabled={!emailTo.trim() || !emailSubject.trim()}
                onClick={() => void handleSendEmail()}
              />
            </div>
          </div>
        </TabPanel>
      </TabView>
    </Dialog>
  );
};
