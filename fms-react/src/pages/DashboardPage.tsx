import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Tag } from 'primereact/tag';
import { InputText } from 'primereact/inputtext';
import { fmsApi } from '../api/endpoints';
import type { ApiCatalogEndpoint, HealthResponse } from '../api/types';
import { useAuth } from '../context/AuthContext';
import { resolveFormRoute } from '../utils/formRouting';

export const DashboardPage: React.FC = () => {
  const { user, modules } = useAuth();
  const navigate = useNavigate();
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

  const totalForms = useMemo(
    () => modules.reduce((acc, m) => acc + (m.forms?.length || 0), 0),
    [modules]
  );

  const filteredEndpoints = useMemo(
    () =>
      endpoints.filter(
        (ep) =>
          ep.path.toLowerCase().includes(filter.toLowerCase()) ||
          ep.method.toLowerCase().includes(filter.toLowerCase()) ||
          ep.handler.toLowerCase().includes(filter.toLowerCase())
      ),
    [endpoints, filter]
  );

  return (
    <div className="flex flex-column gap-4">
      <div className="fms-hero">
        <div>
          <div className="flex align-items-center gap-2 mb-2">
            <span className="fms-status-dot" />
            <span className="text-xs uppercase font-semibold" style={{ color: '#93c5fd', letterSpacing: '0.08em' }}>
              {health?.status === 'UP' ? `Sistem Aktif • ${health.apiVersion}` : 'Bağlantı Hazır'}
            </span>
          </div>
          <h1 className="m-0 text-2xl font-bold text-white">
            Hoş geldiniz, {user?.memberName || user?.displayName || user?.username}
          </h1>
          <p className="mt-2 mb-0 text-sm" style={{ color: '#cbd5e1' }}>
            {user?.username}
            {user?.tenant ? ` (${user.tenant})` : ''}
            {user?.email ? ` • ${user.email}` : ''} • Sol menüden veya aşağıdaki modül kartlarından formlara hızlıca erişebilirsiniz.
          </p>
        </div>

        <div className="flex flex-wrap gap-2">
          {user?.roles?.map((r) => (
            <Tag
              key={r}
              value={r}
              style={{
                background: 'rgba(255,255,255,0.12)',
                color: '#f8fafc',
                border: '1px solid rgba(255,255,255,0.18)',
              }}
            />
          ))}
        </div>
      </div>

      <div className="grid">
        <div className="col-12 sm:col-6 lg:col-3">
          <div className="fms-stat-card">
            <div className="fms-stat-icon" style={{ background: '#eff6ff', color: '#2563eb' }}>
              <i className="pi pi-folder" />
            </div>
            <div>
              <div className="text-xs font-semibold uppercase text-500">Modüller</div>
              <div className="text-2xl font-bold text-900">{modules.length}</div>
            </div>
          </div>
        </div>

        <div className="col-12 sm:col-6 lg:col-3">
          <div className="fms-stat-card">
            <div className="fms-stat-icon" style={{ background: '#f0fdf4', color: '#16a34a' }}>
              <i className="pi pi-table" />
            </div>
            <div>
              <div className="text-xs font-semibold uppercase text-500">Yetkili Formlar</div>
              <div className="text-2xl font-bold text-900">{totalForms}</div>
            </div>
          </div>
        </div>

        <div className="col-12 sm:col-6 lg:col-3">
          <div className="fms-stat-card">
            <div className="fms-stat-icon" style={{ background: '#fef3c7', color: '#d97706' }}>
              <i className="pi pi-bolt" />
            </div>
            <div>
              <div className="text-xs font-semibold uppercase text-500">REST Uç Noktaları</div>
              <div className="text-2xl font-bold text-900">{endpoints.length}</div>
            </div>
          </div>
        </div>

        <div className="col-12 sm:col-6 lg:col-3">
          <div className="fms-stat-card">
            <div className="fms-stat-icon" style={{ background: '#f3e8ff', color: '#9333ea' }}>
              <i className="pi pi-shield" />
            </div>
            <div>
              <div className="text-xs font-semibold uppercase text-500">Aktif Roller</div>
              <div className="text-2xl font-bold text-900">{user?.roles?.length || 0}</div>
            </div>
          </div>
        </div>
      </div>

      {modules.length > 0 && (
        <div>
          <h2 className="text-lg font-semibold text-900 mt-0 mb-3">Hızlı Erişim — Modüller</h2>
          <div className="grid">
            {modules.map((mod) => {
              const modKey = mod.moduleKey || mod.projectKey || mod.name || '';
              const modLabel = mod.name || mod.rawName || modKey;
              return (
                <div key={modKey} className="col-12 md:col-6 lg:col-4">
                  <div className="fms-module-card">
                    <div className="flex align-items-center justify-content-between">
                      <span className="font-semibold text-900 flex align-items-center gap-2">
                        <i className="pi pi-folder-open text-primary" />
                        {modLabel}
                      </span>
                      <Tag value={`${mod.forms?.length || 0} form`} severity="secondary" rounded />
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {(mod.forms || []).slice(0, 6).map((f) => {
                        const targetProject = f.projectKey || mod.projectKey || mod.moduleKey;
                        const targetForm = f.formKey || f.value || '';
                        return (
                          <button
                            key={`${targetProject}:${targetForm}`}
                            type="button"
                            className="fms-form-chip"
                            onClick={() =>
                              navigate(
                                resolveFormRoute(targetProject, targetForm, f.dimension, f.formType)
                              )
                            }
                          >
                            <i className="pi pi-arrow-up-right" style={{ fontSize: '0.7rem' }} />
                            {f.label || f.rawLabel || targetForm}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      <Card
        title="Canlı REST API Kataloğu"
        subTitle="GET /api/v1/catalog • Tüm aktif uç noktalar"
      >
        <div className="mb-3 flex justify-content-between align-items-center flex-wrap gap-2">
          <span className="p-input-icon-left w-full md:w-25rem">
            <i className="pi pi-search" />
            <InputText
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
              placeholder="Uç nokta, HTTP metodu veya handler ara..."
              className="w-full"
            />
          </span>
          <span className="text-sm text-500">
            Gösterilen: <strong>{filteredEndpoints.length}</strong> / {endpoints.length}
          </span>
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
          <Column field="path" header="Path" className="font-mono text-sm" />
          <Column field="handler" header="Handler" className="text-600 text-sm" />
        </DataTable>
      </Card>
    </div>
  );
};
