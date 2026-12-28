import React, { useEffect, useState } from 'react';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Tag } from 'primereact/tag';
import { InputText } from 'primereact/inputtext';
import { fmsApi } from '../api/endpoints';
import type { ApiCatalogEndpoint, HealthResponse } from '../api/types';
import { useAuth } from '../context/AuthContext';

export const DashboardPage: React.FC = () => {
  const { user, modules } = useAuth();
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [endpoints, setEndpoints] = useState<ApiCatalogEndpoint[]>([]);
  const [filter, setFilter] = useState('');

  useEffect(() => {
    void fmsApi.getHealth().then(setHealth).catch(() => setHealth(null));
    void fmsApi
      .getApiCatalog()
      .then((res) => setEndpoints(res.endpoints || []))
      .catch(() => setEndpoints([]));
  }, []);

  const filteredEndpoints = endpoints.filter(
    (ep) =>
      ep.path.toLowerCase().includes(filter.toLowerCase()) ||
      ep.method.toLowerCase().includes(filter.toLowerCase()) ||
      ep.handler.toLowerCase().includes(filter.toLowerCase())
  );

  return (
    <div className="flex flex-column gap-4">
      <div className="grid">
        <div className="col-12 md:col-4">
          <Card title="Kullanıcı">
            <p className="m-0 text-lg font-semibold">{user?.username}</p>
            <p className="mt-1 mb-2 text-600">{user?.email || 'E-posta tanımlı değil'}</p>
            <div className="flex flex-wrap gap-1">
              {user?.roles?.map((r) => (
                <Tag key={r} value={r} severity="secondary" />
              ))}
            </div>
          </Card>
        </div>

        <div className="col-12 md:col-4">
          <Card title="API Durumu">
            <div className="flex align-items-center gap-2">
              <Tag
                value={health?.status || 'BİLİNMİYOR'}
                severity={health?.status === 'UP' ? 'success' : 'warning'}
              />
              <span className="text-700">
                {health ? `${health.module} (${health.apiVersion})` : 'Bağlantı kontrol ediliyor'}
              </span>
            </div>
          </Card>
        </div>

        <div className="col-12 md:col-4">
          <Card title="Modüller & Uç Noktalar">
            <p className="m-0 text-700">
              Erişilebilir Modül: <strong>{modules.length}</strong>
            </p>
            <p className="mt-1 mb-0 text-700">
              Kayıtlı REST Uç Noktası: <strong>{endpoints.length}</strong>
            </p>
          </Card>
        </div>
      </div>

      <Card
        title="Canlı REST API Kataloğu"
        subTitle="GET /api/v1/catalog üzerinden anlık olarak yüklenir"
      >
        <div className="mb-3">
          <InputText
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
            placeholder="Uç nokta, HTTP metodu veya handler ara..."
            className="w-full md:w-25rem"
          />
        </div>
        <DataTable
          value={filteredEndpoints}
          paginator
          rows={10}
          size="small"
          stripedRows
          emptyMessage="Kayıtlı uç nokta bulunamadı."
        >
          <Column
            field="method"
            header="Method"
            style={{ width: '7rem' }}
            body={(row: ApiCatalogEndpoint) => (
              <Tag
                value={row.method}
                severity={
                  row.method === 'GET'
                    ? 'info'
                    : row.method === 'POST'
                      ? 'success'
                      : row.method === 'DELETE'
                        ? 'danger'
                        : 'warning'
                }
              />
            )}
          />
          <Column field="path" header="Path" />
          <Column field="handler" header="Handler" />
        </DataTable>
      </Card>
    </div>
  );
};
