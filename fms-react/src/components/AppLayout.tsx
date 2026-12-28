import React, { useMemo, useState } from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import { Button } from 'primereact/button';
import { PanelMenu } from 'primereact/panelmenu';
import { Tag } from 'primereact/tag';
import type { MenuItem } from 'primereact/menuitem';
import { useAuth } from '../context/AuthContext';

const ADMIN_ROLES = ['architect', 'admin', 'fmsadmin', 'uysadmin', 'ROLE_ADMIN'];

export const AppLayout: React.FC = () => {
  const { user, branding, modules, hasRole, signOut } = useAuth();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const isAdmin = ADMIN_ROLES.some((r) => hasRole(r));

  const menuModel = useMemo<MenuItem[]>(() => {
    const items: MenuItem[] = [
      {
        label: 'Ana Sayfa',
        icon: 'pi pi-home',
        command: () => navigate('/'),
      },
      {
        label: 'Tercihler',
        icon: 'pi pi-sliders-h',
        command: () => navigate('/preferences'),
      },
      {
        label: 'Dışa Aktarımlar',
        icon: 'pi pi-download',
        command: () => navigate('/exports'),
      },
      {
        label: 'MASAK Risk Matrisi',
        icon: 'pi pi-shield',
        command: () => navigate('/masak'),
      },
    ];

    if (isAdmin) {
      items.push({
        label: 'Kullanıcı Yönetimi',
        icon: 'pi pi-users',
        command: () => navigate('/admin/users'),
      });
    }

    for (const mod of modules) {
      const children: MenuItem[] = (mod.forms || []).map((f) => {
        const isPivot =
          f.dimension?.toLowerCase() === '3d' ||
          f.dimension?.toLowerCase() === 'nd' ||
          f.dimension?.toLowerCase() === 'pivot';
        const prefix = isPivot ? '/pivot' : '/forms';
        return {
          label: f.title || f.name || f.key,
          icon: isPivot ? 'pi pi-th-large' : 'pi pi-table',
          command: () =>
            navigate(`${prefix}/${encodeURIComponent(f.projectKey || mod.key)}/${encodeURIComponent(f.key)}`),
        };
      });
      items.push({
        label: mod.title || mod.name || mod.key,
        icon: 'pi pi-folder',
        items: children,
      });
    }

    return items;
  }, [modules, isAdmin, navigate]);

  return (
    <div className="min-h-screen flex flex-column surface-ground">
      <header className="surface-card border-bottom-1 surface-border px-3 py-2 flex align-items-center justify-content-between shadow-1">
        <div className="flex align-items-center gap-2">
          <Button
            icon="pi pi-bars"
            rounded
            text
            aria-label="Menüyü aç/kapat"
            onClick={() => setSidebarOpen((v) => !v)}
          />
          <span className="font-bold text-lg text-900">
            {branding?.title || branding?.titleAcronym || 'FMS'}
          </span>
          <Tag value="React + API v1" severity="info" />
        </div>

        <div className="flex align-items-center gap-3">
          {user && (
            <div className="flex align-items-center gap-2">
              <i className="pi pi-user text-600" />
              <span className="font-medium text-800">{user.username}</span>
              {user.roles?.slice(0, 2).map((role) => (
                <Tag key={role} value={role} severity="secondary" />
              ))}
            </div>
          )}
          <Button
            label="Çıkış"
            icon="pi pi-sign-out"
            severity="secondary"
            outlined
            size="small"
            onClick={signOut}
          />
        </div>
      </header>

      <div className="flex flex-1">
        {sidebarOpen && (
          <aside
            className="surface-card border-right-1 surface-border p-3"
            style={{ width: '18rem', flexShrink: 0 }}
          >
            <PanelMenu model={menuModel} className="w-full" />
          </aside>
        )}

        <main className="flex-1 p-4 overflow-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
};
