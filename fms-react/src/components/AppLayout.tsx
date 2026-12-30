import React, { useEffect, useMemo, useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Button } from 'primereact/button';
import { Tag } from 'primereact/tag';
import { useAuth } from '../context/AuthContext';
import { resolveFormIcon, resolveFormRoute } from '../utils/formRouting';
import { CommandPalette } from './CommandPalette';

const THEME_STORAGE_KEY = 'fms-react-theme';

export const AppLayout: React.FC = () => {
  const { user, branding, modules, signOut } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [menuSearch, setMenuSearch] = useState('');
  const [expandedModules, setExpandedModules] = useState<Record<string, boolean>>({});
  const [commandOpen, setCommandOpen] = useState(false);
  const [theme, setTheme] = useState<'light' | 'dark'>(() => {
    const saved = localStorage.getItem(THEME_STORAGE_KEY);
    return saved === 'dark' ? 'dark' : 'light';
  });

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme);
    localStorage.setItem(THEME_STORAGE_KEY, theme);
  }, [theme]);

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCommandOpen((open) => !open);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  const filteredModules = useMemo(() => {
    const q = menuSearch.trim().toLowerCase();
    if (!q) return modules;
    return modules
      .map((mod) => {
        const modName = (mod.name || mod.rawName || mod.moduleKey).toLowerCase();
        const matchingForms = (mod.forms || []).filter((f) => {
          const label = (f.label || f.rawLabel || f.formKey || '').toLowerCase();
          return label.includes(q) || modName.includes(q);
        });
        if (matchingForms.length === 0 && !modName.includes(q)) {
          return null;
        }
        return { ...mod, forms: matchingForms };
      })
      .filter((m): m is NonNullable<typeof m> => m !== null);
  }, [modules, menuSearch]);

  const toggleModule = (key: string) => {
    setExpandedModules((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const userInitials = useMemo(() => {
    const label = user?.memberName || user?.displayName || user?.username || 'U';
    return label.slice(0, 2).toUpperCase();
  }, [user]);

  const pageTitle = useMemo(() => {
    if (location.pathname === '/') return 'Genel Bakış';
    if (location.pathname.startsWith('/preferences')) return 'Tercihler';
    if (location.pathname.startsWith('/exports')) return 'Dışa Aktarımlar';
    if (location.pathname.startsWith('/masak')) return 'MASAK Risk Matrisi';
    if (location.pathname.startsWith('/pivot/')) return 'Pivot Matrisi';
    if (location.pathname.startsWith('/page/')) return '1D Sayfa Formu';
    if (location.pathname.startsWith('/free-forms/')) return 'Yetki / Serbest Form';
    if (location.pathname.startsWith('/forms/')) return '2D Tablo Formu';
    if (location.pathname.startsWith('/surveys/')) return 'Anket';
    return 'FMS';
  }, [location.pathname]);

  const primaryLinks = [
    { path: '/', label: 'Ana Sayfa', icon: 'pi pi-home' },
    { path: '/exports', label: 'Dışa Aktarımlar', icon: 'pi pi-download' },
    { path: '/masak', label: 'MASAK Risk Matrisi', icon: 'pi pi-shield' },
    { path: '/preferences', label: 'Tercihler', icon: 'pi pi-sliders-h' },
  ];

  return (
    <div className="fms-shell">
      {sidebarOpen && (
        <aside className="fms-sidebar">
          <div className="fms-sidebar-brand">
            <div className="fms-brand-badge">F</div>
            <div className="flex flex-column overflow-hidden">
              <span className="font-bold text-sm text-white white-space-nowrap overflow-hidden text-overflow-ellipsis">
                {branding?.titleAcronym || branding?.title || 'FMS'}
              </span>
              <span className="text-xs" style={{ color: '#94a3b8' }}>
                Unified API Workspace
              </span>
            </div>
          </div>

          <div className="fms-sidebar-search">
            <div className="relative">
              <i
                className="pi pi-search"
                style={{
                  position: 'absolute',
                  left: '0.72rem',
                  top: '50%',
                  transform: 'translateY(-50%)',
                  color: '#94a3b8',
                  fontSize: '0.8rem',
                }}
              />
              <input
                type="text"
                value={menuSearch}
                onChange={(e) => setMenuSearch(e.target.value)}
                placeholder="Menüde filtrele..."
              />
            </div>
          </div>

          <nav className="fms-sidebar-nav">
            <div className="fms-nav-section-label">Genel</div>
            {primaryLinks.map((link) => {
              const isActive =
                link.path === '/'
                  ? location.pathname === '/'
                  : location.pathname.startsWith(link.path);
              return (
                <button
                  key={link.path}
                  type="button"
                  className={`fms-nav-item ${isActive ? 'active' : ''}`}
                  onClick={() => navigate(link.path)}
                >
                  <i className={link.icon} />
                  <span>{link.label}</span>
                </button>
              );
            })}

            <div className="fms-nav-section-label mt-2">Modüller ({filteredModules.length})</div>

            {filteredModules.map((mod) => {
              const modKey = mod.moduleKey || mod.projectKey || mod.name || '';
              const modLabel = mod.name || mod.rawName || modKey;
              const forms = mod.forms || [];
              const isExpanded = Boolean(menuSearch.trim()) || Boolean(expandedModules[modKey]);

              return (
                <div key={modKey}>
                  <button
                    type="button"
                    className="fms-nav-group-btn"
                    onClick={() => toggleModule(modKey)}
                  >
                    <span className="flex align-items-center gap-2 overflow-hidden">
                      <i
                        className={`pi ${isExpanded ? 'pi-folder-open' : 'pi-folder'}`}
                        style={{ color: '#60a5fa', fontSize: '0.85rem' }}
                      />
                      <span className="white-space-nowrap overflow-hidden text-overflow-ellipsis">
                        {modLabel}
                      </span>
                    </span>
                    <span className="flex align-items-center gap-2 flex-shrink-0">
                      <span className="fms-count-pill">{forms.length}</span>
                      <i
                        className={`pi ${isExpanded ? 'pi-chevron-down' : 'pi-chevron-right'}`}
                        style={{ fontSize: '0.7rem', color: '#64748b' }}
                      />
                    </span>
                  </button>

                  {isExpanded && forms.length > 0 && (
                    <div className="fms-nav-children">
                      {forms.map((f) => {
                        const targetProject = f.projectKey || mod.projectKey || mod.moduleKey;
                        const targetForm = f.formKey || f.value || '';
                        const targetPath = resolveFormRoute(
                          targetProject,
                          targetForm,
                          f.dimension,
                          f.formType
                        );
                        const isActive = location.pathname === targetPath;

                        return (
                          <button
                            key={`${targetProject}:${targetForm}`}
                            type="button"
                            className={`fms-nav-child ${isActive ? 'active' : ''}`}
                            onClick={() => navigate(targetPath)}
                          >
                            <i
                              className={resolveFormIcon(f.dimension, f.formType)}
                              style={{ fontSize: '0.75rem' }}
                            />
                            <span className="white-space-nowrap overflow-hidden text-overflow-ellipsis">
                              {f.label || f.rawLabel || targetForm}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  )}
                </div>
              );
            })}
          </nav>

          <div className="fms-sidebar-footer">
            <span className="flex align-items-center gap-2">
              <span className="fms-status-dot" />
              <span>REST API v1</span>
            </span>
            <span style={{ opacity: 0.75 }}>Shared Services</span>
          </div>
        </aside>
      )}

      <div className="fms-main">
        <header className="fms-topbar">
          <div className="flex align-items-center gap-3 min-w-0">
            <Button
              icon={sidebarOpen ? 'pi pi-angle-double-left' : 'pi pi-bars'}
              rounded
              text
              severity="secondary"
              aria-label="Menüyü aç/kapat"
              onClick={() => setSidebarOpen((v) => !v)}
            />
            <div className="flex align-items-center gap-2 overflow-hidden">
              <span className="font-bold text-900 text-base white-space-nowrap">{pageTitle}</span>
              <span className="text-400 hidden sm:inline">•</span>
              <span className="text-500 text-sm hidden sm:inline white-space-nowrap overflow-hidden text-overflow-ellipsis">
                {branding?.title || 'FMS'}
              </span>
            </div>
          </div>

          <div className="flex align-items-center gap-2 md:gap-3">
            <button
              type="button"
              className="fms-cmd-trigger hidden lg:inline-flex"
              onClick={() => setCommandOpen(true)}
            >
              <span className="flex align-items-center gap-2">
                <i className="pi pi-search" style={{ fontSize: '0.8rem' }} />
                <span>Hızlı git...</span>
              </span>
              <kbd className="fms-kbd">Ctrl K</kbd>
            </button>

            <Button
              icon={theme === 'dark' ? 'pi pi-sun' : 'pi pi-moon'}
              rounded
              text
              severity="secondary"
              tooltip={theme === 'dark' ? 'Açık Tema' : 'Koyu Tema'}
              tooltipOptions={{ position: 'bottom' }}
              aria-label="Tema değiştir"
              onClick={() => setTheme((prev) => (prev === 'dark' ? 'light' : 'dark'))}
            />

            {user && (
              <div className="fms-user-pill">
                <div className="fms-avatar">{userInitials}</div>
                <div className="hidden md:flex flex-column pr-1">
                  <span className="font-semibold text-xs text-900 line-height-2">
                    {user.memberName || user.displayName || user.username}
                  </span>
                  <span className="text-xs text-500 line-height-1">
                    {user.memberName && user.memberName !== user.username
                      ? `${user.username}${user.roles?.length ? ` • ${user.roles[0]}` : ''}`
                      : user.roles?.slice(0, 2).join(', ')}
                  </span>
                </div>
                {user.roles?.length > 2 && (
                  <Tag value={`+${user.roles.length - 2}`} severity="secondary" rounded />
                )}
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

        <main className="fms-content">
          <Outlet />
        </main>
      </div>

      <CommandPalette
        visible={commandOpen}
        onHide={() => setCommandOpen(false)}
        modules={modules}
      />
    </div>
  );
};
