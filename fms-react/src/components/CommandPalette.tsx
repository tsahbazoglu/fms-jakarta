import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Dialog } from 'primereact/dialog';
import { Tag } from 'primereact/tag';
import type { NavigationModuleDto } from '../api/types';
import { resolveFormIcon, resolveFormRoute } from '../utils/formRouting';

interface CommandItem {
  id: string;
  label: string;
  group: string;
  badge: string;
  badgeSeverity: 'info' | 'success' | 'warning' | 'secondary';
  icon: string;
  path: string;
}

interface CommandPaletteProps {
  visible: boolean;
  onHide: () => void;
  modules: NavigationModuleDto[];
}

function resolveTypeBadge(
  dimension?: number | string | null,
  formType?: string | null
): { label: string; severity: 'info' | 'success' | 'warning' | 'secondary' } {
  const ft = (formType || '').trim();
  if (ft === 'YetkiBelgeleri.java' || ft === 'DayanakVarliklari.java') {
    return { label: 'Yetki Formu', severity: 'warning' };
  }
  const d = String(dimension ?? '').toLowerCase();
  if (d === '1' || d === 'page' || d === '1d') return { label: '1D Sayfa', severity: 'success' };
  if (d === '3' || d.includes('pivot') || d === '3d') return { label: 'Pivot', severity: 'info' };
  return { label: '2D Tablo', severity: 'secondary' };
}

export const CommandPalette: React.FC<CommandPaletteProps> = ({
  visible,
  onHide,
  modules,
}) => {
  const navigate = useNavigate();
  const [query, setQuery] = useState('');
  const [activeIndex, setActiveIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement>(null);

  const allItems = useMemo<CommandItem[]>(() => {
    const items: CommandItem[] = [
      {
        id: 'nav:home',
        label: 'Ana Sayfa — Genel Bakış',
        group: 'Genel',
        badge: 'Sayfa',
        badgeSeverity: 'info',
        icon: 'pi pi-home',
        path: '/',
      },
      {
        id: 'nav:masak',
        label: 'MASAK Risk Matrisi',
        group: 'Genel',
        badge: 'Modül',
        badgeSeverity: 'warning',
        icon: 'pi pi-shield',
        path: '/masak',
      },
      {
        id: 'nav:exports',
        label: 'Dışa Aktarımlar',
        group: 'Genel',
        badge: 'Dosyalar',
        badgeSeverity: 'secondary',
        icon: 'pi pi-download',
        path: '/exports',
      },
      {
        id: 'nav:preferences',
        label: 'Kullanıcı Tercihleri',
        group: 'Genel',
        badge: 'Ayarlar',
        badgeSeverity: 'secondary',
        icon: 'pi pi-sliders-h',
        path: '/preferences',
      },
    ];

    for (const mod of modules) {
      const modLabel = mod.name || mod.rawName || mod.moduleKey || 'Modül';
      for (const f of mod.forms || []) {
        const targetProject = f.projectKey || mod.projectKey || mod.moduleKey;
        const targetForm = f.formKey || f.value || '';
        const badge = resolveTypeBadge(f.dimension, f.formType);
        items.push({
          id: `form:${targetProject}:${targetForm}`,
          label: f.label || f.rawLabel || targetForm,
          group: modLabel,
          badge: badge.label,
          badgeSeverity: badge.severity,
          icon: resolveFormIcon(f.dimension, f.formType),
          path: resolveFormRoute(targetProject, targetForm, f.dimension, f.formType),
        });
      }
    }
    return items;
  }, [modules]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return allItems.slice(0, 14);
    return allItems
      .filter(
        (item) =>
          item.label.toLowerCase().includes(q) ||
          item.group.toLowerCase().includes(q) ||
          item.badge.toLowerCase().includes(q)
      )
      .slice(0, 20);
  }, [allItems, query]);

  useEffect(() => {
    if (visible) {
      setQuery('');
      setActiveIndex(0);
      setTimeout(() => inputRef.current?.focus(), 40);
    }
  }, [visible]);

  useEffect(() => {
    setActiveIndex(0);
  }, [query]);

  const selectItem = (item: CommandItem) => {
    onHide();
    navigate(item.path);
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault();
      setActiveIndex((prev) => (filtered.length ? (prev + 1) % filtered.length : 0));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setActiveIndex((prev) =>
        filtered.length ? (prev - 1 + filtered.length) % filtered.length : 0
      );
    } else if (e.key === 'Enter' && filtered[activeIndex]) {
      e.preventDefault();
      selectItem(filtered[activeIndex]);
    }
  };

  return (
    <Dialog
      visible={visible}
      onHide={onHide}
      showHeader={false}
      dismissableMask
      style={{ width: 'min(620px, 92vw)' }}
      contentClassName="p-0"
      className="fms-cmd-dialog"
    >
      <div className="fms-cmd-input-wrap">
        <i className="pi pi-search fms-cmd-search-icon" />
        <input
          ref={inputRef}
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          onKeyDown={handleKeyDown}
          placeholder="Form, modül veya sayfa ara..."
          className="fms-cmd-input"
        />
        <kbd className="fms-kbd">ESC</kbd>
      </div>

      <div className="fms-cmd-list">
        {filtered.length === 0 ? (
          <div className="fms-cmd-empty">
            <i className="pi pi-inbox text-2xl mb-2 block" />
            <div>"{query}" ile eşleşen form veya sayfa bulunamadı.</div>
          </div>
        ) : (
          filtered.map((item, idx) => (
            <button
              key={item.id}
              type="button"
              className={`fms-cmd-item ${idx === activeIndex ? 'is-selected' : ''}`}
              onMouseEnter={() => setActiveIndex(idx)}
              onClick={() => selectItem(item)}
            >
              <span className="fms-cmd-item-left">
                <span className="fms-cmd-item-icon">
                  <i className={item.icon} />
                </span>
                <span className="flex flex-column text-left overflow-hidden">
                  <span className="fms-cmd-item-label">{item.label}</span>
                  <span className="fms-cmd-item-group">{item.group}</span>
                </span>
              </span>
              <Tag value={item.badge} severity={item.badgeSeverity} rounded />
            </button>
          ))
        )}
      </div>

      <div className="fms-cmd-footer">
        <span>
          <kbd className="fms-kbd">↑</kbd> <kbd className="fms-kbd">↓</kbd> gezin
        </span>
        <span>
          <kbd className="fms-kbd">↵</kbd> aç
        </span>
        <span>{allItems.length} hedef</span>
      </div>
    </Dialog>
  );
};
