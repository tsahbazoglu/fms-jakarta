import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Button } from 'primereact/button';
import { Toast } from 'primereact/toast';
import { Toolbar } from 'primereact/toolbar';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { ExportFileDto } from '../api/types';

export const ExportsPage: React.FC = () => {
  const toast = useRef<Toast>(null);
  const [files, setFiles] = useState<ExportFileDto[]>([]);
  const [loading, setLoading] = useState(false);

  const loadFiles = useCallback(async () => {
    setLoading(true);
    try {
      const list = await fmsApi.listExports();
      setFiles(Array.isArray(list) ? list : []);
    } catch (err) {
      const detail =
        err instanceof ApiClientError
          ? err.message
          : 'Dışa aktarılan dosyalar yüklenirken bir hata oluştu.';
      toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadFiles();
  }, [loadFiles]);

  const handleDelete = async (fileName: string) => {
    try {
      await fmsApi.deleteExport(fileName);
      toast.current?.show({
        severity: 'info',
        summary: 'Silindi',
        detail: `${fileName} silindi.`,
        life: 3000,
      });
      await loadFiles();
    } catch (err) {
      const detail =
        err instanceof ApiClientError ? err.message : 'Dosya silinirken bir hata oluştu.';
      toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
    }
  };

  return (
    <Card title="Dışa Aktarılan Dosyalar" subTitle="/api/v1/exports">
      <Toast ref={toast} />

      <Toolbar
        className="mb-3"
        end={
          <Button
            label="Yenile"
            icon="pi pi-refresh"
            severity="secondary"
            outlined
            size="small"
            onClick={() => void loadFiles()}
          />
        }
      />

      <DataTable
        value={files}
        loading={loading}
        paginator
        rows={15}
        size="small"
        stripedRows
        emptyMessage="Dışa aktarılmış dosya bulunamadı."
      >
        <Column field="fileName" header="Dosya Adı" />
        <Column field="sizeBytes" header="Boyut (Bayt)" style={{ width: '10rem' }} />
        <Column field="lastModified" header="Tarih" style={{ width: '14rem' }} />
        <Column
          header="İşlem"
          style={{ width: '8rem' }}
          body={(row: ExportFileDto) => (
            <div className="flex gap-1">
              {row.downloadUrl && (
                <a href={row.downloadUrl} target="_blank" rel="noreferrer">
                  <Button icon="pi pi-download" rounded text size="small" />
                </a>
              )}
              <Button
                icon="pi pi-trash"
                rounded
                text
                severity="danger"
                size="small"
                onClick={() => void handleDelete(row.fileName)}
              />
            </div>
          )}
        />
      </DataTable>
    </Card>
  );
};
