import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card } from 'primereact/card';
import { DataTable } from 'primereact/datatable';
import { Column } from 'primereact/column';
import { Tag } from 'primereact/tag';
import { InputText } from 'primereact/inputtext';
import { Button } from 'primereact/button';
import { fmsApi } from '../api/endpoints';
import type { ApiCatalogEndpoint, HealthResponse } from '../api/types';
import { useAuth } from '../context/AuthContext';
import { resolveFormIcon, resolveFormRoute } from '../utils/formRouting';

export const DashboardPage: React.FC = () => {
  const { user, modules } = useAuth();
  const navigate = useNavigate();
  const [health, setHealth] = useState<HealthResponse | null>(null);
  const [endpoints, setEndpoints] = useState<ApiCatalogEndpoint[]>([]);
  const [filter, setFilter] = useState('');
  const [moduleSearch, setModuleSearch] = useState('');
  const [showCatalog, setShowCatalog] = useState(false);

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

  const filteredModules = useMemo(() => {
    const q = moduleSearch.trim().toLowerCase();
    if (!q) return modules;
    return modules
      .map((mod) => {
        const modName = (mod.name || mod.rawName || mod.moduleKey || '').toLowerCase();
        const forms = (mod.forms || []).filter((f) => {
          const label = (f.label || f.rawLabel || f.formKey || '').toLowerCase();
          return label.includes(q) || modName.includes(q);
        });
        if (!forms.length && !modName.includes(q)) return null;
        return { ...mod, forms };
      })
      .filter((m): m is NonNullable<typeof m> => m !== null);
  }, [modules, moduleSearch]);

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
        <div className="flex flex-column gap-2" style={{ maxWidth: '720px' }}>
          <div className="flex align-items-center gap-2">
            <span className="fms-status-dot" />
            <span
              className="text-xs uppercase font-semibold"
              style={{ color: '#93c5fd', letterSpacing: '0.09em' }}
            >
              {health?.status === 'UP'
                ? `Sistem Aktif • API ${health.apiVersion}`
                : 'REST API Bağlantısı Hazır'}
            </span>
          </div>
          <h1 className="m-0 text-3xl font-bold text-white" style={{ letterSpacing: '-0.02em' }}>
            Hoş geldiniz, {user?.memberName || user?.displayName || user?.username}
          </h1>
          <p className="m-0 text-sm line-height-3" style={{ color: '#cbd5e1' }}>
            {user?.username}
            {user?.tenant ? ` (${user.tenant})` : ''}
            {user?.email ? ` • ${user.email}` : ''} — Hızlı geçiş için{' '}
            <kbd
              style={{
                background: 'rgba(255,255,255,0.14)',
                border: '1px solid rgba(255,255,255,0.22)',
                borderRadius: '6px',
                padding: '0.08rem 0.42rem',
                fontSize: '0.75rem',
                color: '#f8fafc',
              }}
            >
              Ctrl+K
            </kbd>{' '}
            kullanabilir veya aşağıdaki modül kartlarından formları açabilirsiniz.
          </p>

          <div className="flex flex-wrap gap-2 mt-2">
            <Button
              label="MASAK Risk Matrisi"
              icon="pi pi-shield"
              size="small"
              style={{
                background: 'rgba(255,255,255,0.14)',
                border: '1px solid rgba(255,255,255,0.24)',
                color: '#ffffff',
              }}
              onClick={() => navigate('/masak')}
            />
            <Button
              label="Dışa Aktarımlar"
              icon="pi pi-download"
              size="small"
              style={{
                background: 'rgba(255,255,255,0.08)',
                border: '1px solid rgba(255,255,255,0.18)',
                color: '#e2e8f0',
              }}
              onClick={() => navigate('/exports')}
            />
            <Button
              label={showCatalog ? 'API Kataloğunu Gizle' : `API Kataloğu (${endpoints.length})`}
              icon="pi pi-bolt"
              size="small"
              style={{
                background: 'rgba(255,255,255,0.08)',
                border: '1px solid rgba(255,255,255,0.18)',
                color: '#e2e8f0',
              }}
              onClick={() => setShowCatalog((v) => !v)}
            />
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          {user?.roles?.map((r) => (
            <Tag
              key={r}
              value={r}
              rounded
              style={{
                background: 'rgba(255,255,255,0.12)',
                color: '#f8fafc',
                border: '1px solid rgba(255,255,255,0.2)',
                padding: '0.32rem 0.72rem',
              }}
            />
          ))}
        </div>
      </div>

      <div className="grid">
        <div className="col-12 sm:col-6 lg:col-3">
          <div className="fms-stat-card">
            <div className="fms-stat-icon" style={{ background: 'rgba(37, 99, 235, 0.12)', color: '#2563eb' }}>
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
            <div className="fms-stat-icon" style={{ background: 'rgba(22, 163, 74, 0.12)', color: '#16a34a' }}>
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
            <div className="fms-stat-icon" style={{ background: 'rgba(217, 119, 6, 0.12)', color: '#d97706' }}>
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
            <div className="fms-stat-icon" style={{ background: 'rgba(147, 51, 234, 0.12)', color: '#9333ea' }}>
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
          <div className="flex flex-wrap align-items-center justify-content-between gap-3 mb-3">
            <div>
              <h2 className="text-lg font-bold text-900 m-0">Hızlı Erişim — Modüller</h2>
              <span className="text-xs text-500">
                Yetkili olduğunuz tüm modül ve formlar tek bir servis katmanından beslenir
              </span>
            </div>
            <span className="p-input-icon-left w-full sm:w-18rem">
              <i className="pi pi-search" />
              <InputText
                value={moduleSearch}
                onChange={(e) => setModuleSearch(e.target.value)}
                placeholder="Modül veya form filtrele..."
                className="w-full p-inputtext-sm"
              />
            </span>
          </div>

          <div className="grid">
            {filteredModules.map((mod) => {
              const modKey = mod.moduleKey || mod.projectKey || mod.name || '';
              const modLabel = mod.name || mod.rawName || modKey;
              return (
                <div key={modKey} className="col-12 md:col-6 lg:col-4">
                  <div className="fms-module-card">
                    <div className="flex align-items-center justify-content-between gap-2">
                      <span className="font-bold text-900 flex align-items-center gap-2">
                        <i className="pi pi-folder-open text-primary" />
                        {modLabel}
                      </span>
                      <Tag value={`${mod.forms?.length || 0} form`} severity="secondary" rounded />
                    </div>
                    <div className="flex flex-wrap gap-2">
                      {(mod.forms || []).slice(0, 8).map((f) => {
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
                            <i
                              className={resolveFormIcon(f.dimension, f.formType)}
                              style={{ fontSize: '0.72rem' }}
                            />
                            {f.label || f.rawLabel || targetForm}
                          </button>
                        );
                      })}
                      {(mod.forms?.length || 0) > 8 && (
                        <span className="text-xs text-500 align-self-center pl-1">
                          +{(mod.forms?.length || 0) - 8} daha
                        </span>
                      )}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {showCatalog && (
        <Card
          title="Canlı REST API Kataloğu"
          subTitle="GET /api/v1/catalog • React ve JSF aynı @ApplicationScoped servis katmanını kullanır"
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
      )}
    </div>
  );
};
