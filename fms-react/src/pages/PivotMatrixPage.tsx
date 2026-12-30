import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { Button } from 'primereact/button';
import { InputText } from 'primereact/inputtext';
import { Dropdown } from 'primereact/dropdown';
import { ProgressBar } from 'primereact/progressbar';
import { Tag } from 'primereact/tag';
import { Toast } from 'primereact/toast';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, FormFieldDto, PivotAxisOption, PivotMatrixResponse } from '../api/types';

interface AxisEntry {
  key: string;
  label: string;
  coords: Record<string, unknown>;
  measureKey?: string;
  readonly?: boolean;
  isTotal?: boolean;
}

function buildTuple(
  doc: Record<string, unknown>,
  fields: string[],
  optionLabelMaps: Record<string, Map<string, string>>
): { key: string; label: string; coords: Record<string, unknown> } {
  const keyParts: string[] = [];
  const labelParts: string[] = [];
  const coords: Record<string, unknown> = {};

  for (const f of fields) {
    const raw = doc[f];
    const keyVal = raw != null ? String(raw) : '';
    keyParts.push(keyVal);
    coords[f] = raw;

    const explicitLabel = doc[`${f}_label`];
    const optLabel = optionLabelMaps[f]?.get(keyVal);
    labelParts.push(
      explicitLabel != null && String(explicitLabel).trim() !== ''
        ? String(explicitLabel)
        : optLabel || keyVal
    );
  }
  return {
    key: keyParts.join('@@'),
    label: labelParts.join(' / ') || '—',
    coords,
  };
}

function formatNumber(n: number): string {
  return new Intl.NumberFormat('tr-TR', { maximumFractionDigits: 2 }).format(n);
}

function sanitizeAxisHtml(html: string): string {
  return html
    .replace(/<(script|iframe|object|embed|style)[^>]*>[\s\S]*?<\/\1>/gi, '')
    .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '');
}

function stripHtml(html: string): string {
  return html
    .replace(/<br\s*\/?>/gi, ' ')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/\s+/g, ' ')
    .trim();
}

/**
 * Safely renders FMS axis labels containing HTML formatting (<b>, <br/>, &nbsp;, etc.).
 */
const RichAxisLabel: React.FC<{ text: string }> = ({ text }) => (
  <div
    className="line-height-2"
    dangerouslySetInnerHTML={{ __html: sanitizeAxisHtml(text) }}
  />
);

function parseNumeric(val: unknown): number | null {
  if (typeof val === 'number' && !Number.isNaN(val)) return val;
  if (typeof val === 'string' && val.trim() !== '') {
    const n = Number(val.replace(',', '.'));
    if (!Number.isNaN(n)) return n;
  }
  return null;
}

function buildMatrixModel(
  matrix: PivotMatrixResponse | null,
  fieldLabel: (key: string) => string
) {
  const empty = {
    layoutMode: 'dim-x-dim' as 'measures-on-x' | 'measures-on-y' | 'dim-x-dim',
    rowEntries: [] as AxisEntry[],
    colEntries: [] as AxisEntry[],
    cellLookup: new Map<string, Record<string, unknown>>(),
  };
  if (!matrix) return empty;

  const xMeasures = matrix.xMeasures || [];
  const yMeasures = matrix.yMeasures || [];
  const xDims = matrix.xDimensions ?? matrix.xFields ?? [];
  const yDims = matrix.yDimensions ?? matrix.yFields ?? [];
  const xOpts = matrix.xOptions || {};
  const yOpts = matrix.yOptions || {};

  const toLabelMap = (optsByField: Record<string, PivotAxisOption[]>) => {
    const out: Record<string, Map<string, string>> = {};
    for (const [fk, list] of Object.entries(optsByField)) {
      const m = new Map<string, string>();
      for (const opt of list || []) {
        m.set(String(opt.value), opt.label);
      }
      out[fk] = m;
    }
    return out;
  };

  const xLabelMaps = toLabelMap(xOpts);
  const yLabelMaps = toLabelMap(yOpts);

  // FMS Pivot convention (matching PivotDataModelHandson.java):
  //   X-IKS (xFields / xDimensions / xMeasures) -> ROWS
  //   Y-IGREK (yFields / yDimensions / yMeasures) -> COLUMNS

  // Shape 1: Measures on Y-IGREK (columns), X-IKS has dimension rows
  if (yMeasures.length > 0 && xMeasures.length === 0) {
    const cols: AxisEntry[] = yMeasures.map((mk) => ({
      key: mk,
      label: fieldLabel(mk),
      coords: {},
      measureKey: mk,
      isTotal: fieldLabel(mk).trim().toLowerCase() === 'toplam',
    }));

    const rows: AxisEntry[] = [];
    const rowSet = new Set<string>();
    const lookup = new Map<string, Record<string, unknown>>();

    if (xDims.length === 1 && xOpts[xDims[0]]?.length) {
      const xf = xDims[0];
      for (const opt of xOpts[xf]) {
        const rk = String(opt.value);
        if (!rowSet.has(rk)) {
          rowSet.add(rk);
          rows.push({
            key: rk,
            label: opt.label,
            coords: { [xf]: opt.value },
            readonly: opt.readonly,
          });
        }
      }
    }

    for (const cell of matrix.cells || []) {
      const t =
        xDims.length > 0
          ? buildTuple(cell, xDims, xLabelMaps)
          : { key: 'ALL', label: 'Genel', coords: {} };
      if (!rowSet.has(t.key)) {
        rowSet.add(t.key);
        rows.push({ key: t.key, label: t.label, coords: t.coords });
      }
      lookup.set(t.key, cell);
    }

    return { layoutMode: 'measures-on-x' as const, rowEntries: rows, colEntries: cols, cellLookup: lookup };
  }

  // Shape 2: Measures on X-IKS (rows), Y-IGREK has dimension columns
  if (xMeasures.length > 0 && yMeasures.length === 0) {
    const rows: AxisEntry[] = xMeasures.map((mk) => ({
      key: mk,
      label: fieldLabel(mk),
      coords: {},
      measureKey: mk,
    }));

    const cols: AxisEntry[] = [];
    const colSet = new Set<string>();
    const lookup = new Map<string, Record<string, unknown>>();

    if (yDims.length === 1 && yOpts[yDims[0]]?.length) {
      const yf = yDims[0];
      for (const opt of yOpts[yf]) {
        const ck = String(opt.value);
        if (!colSet.has(ck)) {
          colSet.add(ck);
          cols.push({
            key: ck,
            label: opt.label,
            coords: { [yf]: opt.value },
            readonly: opt.readonly,
            isTotal: opt.label.trim().toLowerCase() === 'toplam' || opt.readonly,
          });
        }
      }
    }

    for (const cell of matrix.cells || []) {
      const t =
        yDims.length > 0
          ? buildTuple(cell, yDims, yLabelMaps)
          : { key: 'ALL', label: 'Değer', coords: {} };
      if (!colSet.has(t.key)) {
        colSet.add(t.key);
        cols.push({
          key: t.key,
          label: t.label,
          coords: t.coords,
          isTotal: t.label.trim().toLowerCase() === 'toplam',
        });
      }
      lookup.set(t.key, cell);
    }

    return { layoutMode: 'measures-on-y' as const, rowEntries: rows, colEntries: cols, cellLookup: lookup };
  }

  // Shape 3: Classic Dimension x Dimension (X-IKS = rows, Y-IGREK = columns)
  const rows: AxisEntry[] = [];
  const cols: AxisEntry[] = [];
  const rowSet = new Set<string>();
  const colSet = new Set<string>();
  const lookup = new Map<string, Record<string, unknown>>();

  if (xDims.length === 1 && xOpts[xDims[0]]?.length) {
    const xf = xDims[0];
    for (const opt of xOpts[xf]) {
      const rk = String(opt.value);
      if (!rowSet.has(rk)) {
        rowSet.add(rk);
        rows.push({ key: rk, label: opt.label, coords: { [xf]: opt.value }, readonly: opt.readonly });
      }
    }
  }
  if (yDims.length === 1 && yOpts[yDims[0]]?.length) {
    const yf = yDims[0];
    for (const opt of yOpts[yf]) {
      const ck = String(opt.value);
      if (!colSet.has(ck)) {
        colSet.add(ck);
        cols.push({
          key: ck,
          label: opt.label,
          coords: { [yf]: opt.value },
          readonly: opt.readonly,
          isTotal: opt.label.trim().toLowerCase() === 'toplam' || opt.readonly,
        });
      }
    }
  }

  for (const cell of matrix.cells || []) {
    const rt =
      xDims.length > 0
        ? buildTuple(cell, xDims, xLabelMaps)
        : { key: 'ALL', label: 'Tümü', coords: {} };
    const ct =
      yDims.length > 0
        ? buildTuple(cell, yDims, yLabelMaps)
        : { key: 'VAL', label: 'Değer', coords: {} };

    if (!rowSet.has(rt.key)) {
      rowSet.add(rt.key);
      rows.push({ key: rt.key, label: rt.label, coords: rt.coords });
    }
    if (!colSet.has(ct.key)) {
      colSet.add(ct.key);
      cols.push({
        key: ct.key,
        label: ct.label,
        coords: ct.coords,
        isTotal: ct.label.trim().toLowerCase() === 'toplam',
      });
    }
    lookup.set(`${rt.key}||${ct.key}`, cell);
  }

  return { layoutMode: 'dim-x-dim' as const, rowEntries: rows, colEntries: cols, cellLookup: lookup };
}

export const PivotMatrixPage: React.FC = () => {
  const { projectKey = '', formKey = '' } = useParams();
  const navigate = useNavigate();
  const toast = useRef<Toast>(null);

  const [metadata, setMetadata] = useState<FormDefinitionDto | null>(null);
  const [matrix, setMatrix] = useState<PivotMatrixResponse | null>(null);
  const [zFilter, setZFilter] = useState<Record<string, string>>({});
  const [selectedMeasure, setSelectedMeasure] = useState<string>('');
  const [dirtyMap, setDirtyMap] = useState<Map<string, Record<string, unknown>>>(new Map());
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [showNotes, setShowNotes] = useState(false);

  // Comparison / History panel state (matching 8080's "Karşılaştırma" section)
  const [compareZFilter, setCompareZFilter] = useState<Record<string, string>>({});
  const [compareMatrix, setCompareMatrix] = useState<PivotMatrixResponse | null>(null);
  const [compareLoading, setCompareLoading] = useState(false);

  const fieldByKey = useMemo(() => {
    const map = new Map<string, FormFieldDto>();
    for (const f of metadata?.fields || []) {
      map.set(f.key, f);
    }
    return map;
  }, [metadata]);

  const fieldLabel = useCallback(
    (key: string) => {
      const f = fieldByKey.get(key);
      return f?.shortName || f?.name || key;
    },
    [fieldByKey]
  );

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const applyMatrixResponse = (pivotRes: PivotMatrixResponse) => {
    setMatrix(pivotRes);
    setDirtyMap(new Map());
    if (pivotRes.effectiveZFilter) {
      const nextZ: Record<string, string> = {};
      for (const [k, v] of Object.entries(pivotRes.effectiveZFilter)) {
        if (v != null) nextZ[k] = String(v);
      }
      setZFilter(nextZ);
    }
    if (pivotRes.measureFields?.length > 0) {
      setSelectedMeasure((prev) =>
        pivotRes.measureFields.includes(prev) ? prev : pivotRes.measureFields[0]
      );
    }
  };

  const loadMatrix = useCallback(
    async (activeFilter: Record<string, string>, includeMetadata = false) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const cleanFilter: Record<string, unknown> = {};
        for (const [k, v] of Object.entries(activeFilter)) {
          if (v && v.trim() !== '') {
            cleanFilter[k] = v.trim();
          }
        }
        if (includeMetadata) {
          const [metaRes, pivotRes] = await Promise.allSettled([
            fmsApi.getFormMetadata(projectKey, formKey),
            fmsApi.queryPivotMatrix(projectKey, formKey, cleanFilter),
          ]);
          if (metaRes.status === 'fulfilled') {
            setMetadata(metaRes.value);
          } else {
            showError(metaRes.reason, 'Form tanımı yüklenirken bir hata oluştu.');
          }
          if (pivotRes.status === 'fulfilled') {
            applyMatrixResponse(pivotRes.value);
          } else {
            showError(pivotRes.reason, 'Pivot matrisi yüklenirken bir hata oluştu.');
          }
        } else {
          const pivotRes = await fmsApi.queryPivotMatrix(projectKey, formKey, cleanFilter);
          applyMatrixResponse(pivotRes);
        }
      } catch (err) {
        showError(err, 'Pivot matrisi yüklenirken bir hata oluştu.');
      } finally {
        setLoading(false);
      }
    },
    [projectKey, formKey]
  );

  const loadComparisonMatrix = useCallback(
    async (activeFilter: Record<string, string>) => {
      if (!projectKey || !formKey) return;
      setCompareLoading(true);
      try {
        const cleanFilter: Record<string, unknown> = {};
        for (const [k, v] of Object.entries(activeFilter)) {
          if (v && v.trim() !== '') cleanFilter[k] = v.trim();
        }
        const res = await fmsApi.queryPivotMatrix(projectKey, formKey, cleanFilter);
        setCompareMatrix(res);
      } catch (err) {
        showError(err, 'Karşılaştırma verileri yüklenirken bir hata oluştu.');
      } finally {
        setCompareLoading(false);
      }
    },
    [projectKey, formKey]
  );

  useEffect(() => {
    setZFilter({});
    setCompareZFilter({});
    setCompareMatrix(null);
    setShowNotes(false);
    void loadMatrix({}, true);
  }, [projectKey, formKey, loadMatrix]);

  const { layoutMode, rowEntries, colEntries, cellLookup } = useMemo(
    () => buildMatrixModel(matrix, fieldLabel),
    [matrix, fieldLabel]
  );

  const compareModel = useMemo(
    () => buildMatrixModel(compareMatrix, fieldLabel),
    [compareMatrix, fieldLabel]
  );

  const hasExplicitTotalCol = useMemo(
    () => colEntries.some((c) => c.isTotal || c.label.trim().toLowerCase() === 'toplam'),
    [colEntries]
  );

  const getCellDoc = (
    row: AxisEntry,
    col: AxisEntry,
    mode: 'measures-on-x' | 'measures-on-y' | 'dim-x-dim',
    lookup: Map<string, Record<string, unknown>>,
    dirty?: Map<string, Record<string, unknown>>
  ): Record<string, unknown> | undefined => {
    const docKey =
      mode === 'measures-on-x'
        ? row.key
        : mode === 'measures-on-y'
          ? col.key
          : `${row.key}||${col.key}`;
    return dirty?.get(docKey) || lookup.get(docKey);
  };

  const getMeasureForCell = (
    row: AxisEntry,
    col: AxisEntry,
    mode: 'measures-on-x' | 'measures-on-y' | 'dim-x-dim'
  ): string => {
    if (mode === 'measures-on-x') return col.measureKey || '';
    if (mode === 'measures-on-y') return row.measureKey || '';
    return selectedMeasure;
  };

  const computeRowTotal = (
    row: AxisEntry,
    cols: AxisEntry[],
    mode: 'measures-on-x' | 'measures-on-y' | 'dim-x-dim',
    lookup: Map<string, Record<string, unknown>>,
    dirty?: Map<string, Record<string, unknown>>
  ): number | null => {
    let sum = 0;
    let hasNum = false;
    for (const c of cols) {
      if (c.isTotal) continue;
      const doc = getCellDoc(row, c, mode, lookup, dirty);
      const mk = getMeasureForCell(row, c, mode);
      const n = parseNumeric(doc && mk ? doc[mk] : null);
      if (n !== null) {
        sum += n;
        hasNum = true;
      }
    }
    return hasNum ? sum : null;
  };

  const handleCellChange = (row: AxisEntry, col: AxisEntry, rawValue: string) => {
    if (col.readonly || col.isTotal || row.readonly) return;
    const measureKey = getMeasureForCell(row, col, layoutMode);
    if (!measureKey) return;

    const docKey =
      layoutMode === 'measures-on-x'
        ? row.key
        : layoutMode === 'measures-on-y'
          ? col.key
          : `${row.key}||${col.key}`;

    const existing = dirtyMap.get(docKey) || cellLookup.get(docKey) || {};
    const normalized = rawValue.replace(',', '.').trim();
    const parsed: unknown =
      normalized !== '' && !Number.isNaN(Number(normalized)) ? Number(normalized) : rawValue;

    const updatedDoc: Record<string, unknown> = {
      ...row.coords,
      ...col.coords,
      ...existing,
      [measureKey]: parsed,
    };

    setDirtyMap((prev) => {
      const next = new Map(prev);
      next.set(docKey, updatedDoc);
      return next;
    });
  };

  const handleSave = async () => {
    if (dirtyMap.size === 0) return;
    setSaving(true);
    try {
      const cleanFilter: Record<string, unknown> = {};
      for (const [k, v] of Object.entries(zFilter)) {
        if (v && v.trim() !== '') cleanFilter[k] = v.trim();
      }
      const cellsPayload = Array.from(dirtyMap.values()).map((cell) => {
        const cleaned: Record<string, unknown> = {};
        for (const [k, v] of Object.entries(cell)) {
          if (!k.endsWith('_label') && k !== '_id' && k !== 'id') {
            cleaned[k] = v;
          }
        }
        return cleaned;
      });
      const res = await fmsApi.savePivotCells(
        projectKey,
        formKey,
        cleanFilter,
        cellsPayload
      );
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: `${res.savedCount} kayıt güncellendi.`,
        life: 3000,
      });
      await loadMatrix(zFilter);
    } catch (err) {
      showError(err, 'Pivot hücreleri kaydedilirken bir hata oluştu.');
    } finally {
      setSaving(false);
    }
  };

  const handleExportCsv = () => {
    if (rowEntries.length === 0 || colEntries.length === 0) return;
    const headers = [
      rowHeaderTitle,
      ...colEntries.map((c) => stripHtml(c.label)),
      ...(hasExplicitTotalCol ? [] : ['Toplam']),
    ];
    const lines = [headers.map((h) => `"${h.replace(/"/g, '""')}"`).join(';')];
    for (const row of rowEntries) {
      const vals = colEntries.map((col) => {
        if (col.isTotal) {
          const rt = computeRowTotal(row, colEntries, layoutMode, cellLookup, dirtyMap);
          return rt !== null ? String(rt) : '';
        }
        const doc = getCellDoc(row, col, layoutMode, cellLookup, dirtyMap);
        const mk = getMeasureForCell(row, col, layoutMode);
        const v = doc && mk ? doc[mk] : '';
        return v != null ? String(v) : '';
      });
      if (!hasExplicitTotalCol) {
        const rt = computeRowTotal(row, colEntries, layoutMode, cellLookup, dirtyMap);
        vals.push(rt !== null ? String(rt) : '');
      }
      lines.push(
        [`"${stripHtml(row.label).replace(/"/g, '""')}"`, ...vals.map((v) => `"${v}"`)].join(';')
      );
    }
    const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${formKey || 'pivot'}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const handleZFilterChange = (zf: string, nextVal: string) => {
    const updated = { ...zFilter, [zf]: nextVal };
    setZFilter(updated);
    void loadMatrix(updated);
  };

  const handleCompareZChange = (zf: string, nextVal: string) => {
    const updated: Record<string, string> = { ...compareZFilter, [zf]: nextVal };
    if (zFilter.member) {
      updated.member = zFilter.member;
    }
    setCompareZFilter(updated);
    if (nextVal) {
      void loadComparisonMatrix(updated);
    } else {
      setCompareMatrix(null);
    }
  };

  const rowHeaderTitle = useMemo(() => {
    if (layoutMode === 'measures-on-y') return 'Kalem / Ölçüt';
    const xDims = matrix?.xDimensions || matrix?.xFields || [];
    return xDims.length > 0 ? xDims.map(fieldLabel).join(' / ') : '*';
  }, [layoutMode, matrix, fieldLabel]);

  const visibleZFields = useMemo(
    () => (matrix?.zFields || []).filter((zf) => zf !== 'member' || (matrix?.zOptions?.member?.length || 0) > 1),
    [matrix]
  );

  const renderGridTable = (
    rowsList: AxisEntry[],
    colsList: AxisEntry[],
    mode: 'measures-on-x' | 'measures-on-y' | 'dim-x-dim',
    lookup: Map<string, Record<string, unknown>>,
    readonlyGrid: boolean,
    isBusy: boolean
  ) => {
    const showComputedTotal = !colsList.some(
      (c) => c.isTotal || c.label.trim().toLowerCase() === 'toplam'
    );

    const handleExcelKeyDown = (
      e: React.KeyboardEvent<HTMLInputElement>,
      rIdx: number,
      cIdx: number
    ) => {
      if (e.key === 'Enter' || e.key === 'ArrowDown' || e.key === 'ArrowUp') {
        e.preventDefault();
        const nextRow = e.key === 'ArrowUp' ? rIdx - 1 : rIdx + 1;
        const target = document.querySelector<HTMLInputElement>(
          `input[data-excel-cell="${nextRow}-${cIdx}"]`
        );
        if (target) {
          target.focus();
          target.select();
        }
      }
    };

    return (
      <div
        className="fms-excel-wrap"
        style={{
          opacity: isBusy ? 0.55 : 1,
          pointerEvents: isBusy ? 'none' : 'auto',
          transition: 'opacity 0.15s ease',
        }}
      >
        <table className="fms-excel-table">
          <thead>
            <tr>
              <th className="fms-excel-corner">{rowHeaderTitle}</th>
              {colsList.map((col) => (
                <th
                  key={col.key}
                  className={col.isTotal ? 'fms-excel-total-col text-right' : 'text-right'}
                  style={{ minWidth: '140px' }}
                >
                  <RichAxisLabel text={col.label} />
                </th>
              ))}
              {showComputedTotal && (
                <th className="fms-excel-total-col text-right" style={{ minWidth: '125px' }}>
                  Toplam
                </th>
              )}
            </tr>
          </thead>
          <tbody>
            {rowsList.map((row, rowIdx) => {
              const rowTotal = computeRowTotal(
                row,
                colsList,
                mode,
                lookup,
                readonlyGrid ? undefined : dirtyMap
              );
              return (
                <tr key={row.key}>
                  <td className="fms-excel-row-header">
                    <RichAxisLabel text={row.label} />
                  </td>
                  {colsList.map((col, colIdx) => {
                    const docKey =
                      mode === 'measures-on-x'
                        ? row.key
                        : mode === 'measures-on-y'
                          ? col.key
                          : `${row.key}||${col.key}`;
                    const cell = getCellDoc(row, col, mode, lookup, readonlyGrid ? undefined : dirtyMap);
                    const mk = getMeasureForCell(row, col, mode);
                    const isCellReadonly = readonlyGrid || Boolean(col.readonly) || Boolean(col.isTotal) || Boolean(row.readonly);
                    const isDirty = !readonlyGrid && dirtyMap.has(docKey);

                    if (col.isTotal) {
                      return (
                        <td key={col.key} className="fms-excel-total-cell">
                          {rowTotal !== null ? formatNumber(rowTotal) : ''}
                        </td>
                      );
                    }

                    const rawVal = cell && mk ? cell[mk] : '';
                    if (isCellReadonly) {
                      const num = parseNumeric(rawVal);
                      return (
                        <td key={col.key} className="fms-excel-cell">
                          <div className="fms-excel-readonly-cell">
                            {num !== null ? formatNumber(num) : rawVal != null && String(rawVal) !== '' ? String(rawVal) : ''}
                          </div>
                        </td>
                      );
                    }

                    return (
                      <td
                        key={col.key}
                        className={`fms-excel-cell ${isDirty ? 'fms-excel-dirty' : ''}`}
                      >
                        <input
                          type="text"
                          inputMode="decimal"
                          data-excel-cell={`${rowIdx}-${colIdx}`}
                          value={rawVal != null ? String(rawVal) : ''}
                          onChange={(e) => handleCellChange(row, col, e.target.value)}
                          onKeyDown={(e) => handleExcelKeyDown(e, rowIdx, colIdx)}
                          className="fms-excel-input"
                        />
                      </td>
                    );
                  })}
                  {showComputedTotal && (
                    <td className="fms-excel-total-cell">
                      {rowTotal !== null ? formatNumber(rowTotal) : ''}
                    </td>
                  )}
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    );
  };

  return (
    <div className="flex flex-column gap-3">
      <Toast ref={toast} />

      <div className="fms-page-header">
        <div className="flex align-items-center gap-3">
          <div className="fms-page-header-icon">
            <i className="pi pi-th-large" />
          </div>
          <div>
            <div className="text-xs font-semibold uppercase text-500 mb-1">
              {projectKey} / {formKey}
            </div>
            <div className="flex flex-wrap align-items-center gap-2">
              <h1 className="m-0 text-xl md:text-2xl font-bold text-900">
                {metadata?.title || metadata?.name || formKey}
              </h1>
              <Tag value="3D Pivot Matrisi" severity="info" rounded />
              {rowEntries.length > 0 && (
                <Tag
                  value={`${rowEntries.length} satır × ${colEntries.length} sütun`}
                  severity="secondary"
                  rounded
                />
              )}
              {dirtyMap.size > 0 && (
                <Tag value={`${dirtyMap.size} değişiklik`} severity="warning" rounded />
              )}
            </div>
          </div>
        </div>

        <div className="flex flex-wrap gap-2">
          {metadata?.userNote && (
            <Button
              label={showNotes ? 'Açıklamayı Gizle' : 'Açıklamalar'}
              icon="pi pi-info-circle"
              severity="info"
              outlined
              size="small"
              onClick={() => setShowNotes((v) => !v)}
            />
          )}
          <Button
            label="Excel'e Aktar"
            icon="pi pi-file-excel"
            severity="success"
            outlined
            size="small"
            disabled={rowEntries.length === 0}
            onClick={handleExportCsv}
          />
          <Button
            label="Kaydet"
            icon="pi pi-check"
            size="small"
            loading={saving}
            disabled={dirtyMap.size === 0}
            onClick={() => void handleSave()}
          />
          <Button
            icon="pi pi-refresh"
            severity="secondary"
            outlined
            size="small"
            tooltip="Yenile"
            onClick={() => void loadMatrix(zFilter)}
          />
          <Button
            label="Tablo Görünümü"
            icon="pi pi-table"
            severity="secondary"
            outlined
            size="small"
            onClick={() =>
              navigate(
                `/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}?view=table`
              )
            }
          />
        </div>
      </div>

      {showNotes && metadata?.userNote && (
        <Card title="Sayfa Açıklamaları">
          <div
            className="text-sm line-height-3 text-800"
            dangerouslySetInnerHTML={{ __html: metadata.userNote }}
          />
        </Card>
      )}

      {(visibleZFields.length > 0 ||
        (layoutMode === 'dim-x-dim' && (matrix?.measureFields?.length || 0) > 1)) && (
        <Card>
          <div className="grid align-items-end">
            {visibleZFields.map((zf) => {
              const opts = matrix?.zOptions?.[zf];
              return (
                <div key={zf} className="col-12 md:col-4 lg:col-3 flex flex-column gap-1">
                  <label className="font-semibold text-xs uppercase text-500">
                    {fieldLabel(zf)}
                  </label>
                  {opts && opts.length > 0 ? (
                    <Dropdown
                      value={zFilter[zf] || ''}
                      options={opts}
                      optionLabel="label"
                      optionValue="value"
                      filter
                      showClear
                      placeholder={`${fieldLabel(zf)} seçiniz`}
                      className="w-full p-inputtext-sm"
                      onChange={(e) => handleZFilterChange(zf, e.value ? String(e.value) : '')}
                    />
                  ) : (
                    <InputText
                      value={zFilter[zf] || ''}
                      onChange={(e) => setZFilter((prev) => ({ ...prev, [zf]: e.target.value }))}
                      placeholder={`${fieldLabel(zf)}...`}
                      className="w-full p-inputtext-sm"
                    />
                  )}
                </div>
              );
            })}

            {layoutMode === 'dim-x-dim' && (matrix?.measureFields || []).length > 1 && (
              <div className="col-12 md:col-4 lg:col-3 flex flex-column gap-1">
                <label className="font-semibold text-xs uppercase text-500">Ölçüt</label>
                <Dropdown
                  value={selectedMeasure}
                  options={(matrix?.measureFields || []).map((m) => ({
                    label: fieldLabel(m),
                    value: m,
                  }))}
                  onChange={(e) => setSelectedMeasure(e.value)}
                  className="w-full p-inputtext-sm"
                />
              </div>
            )}

            <div className="col-12 md:col-auto flex align-items-end">
              <Button
                label="Sorgula"
                icon="pi pi-search"
                size="small"
                loading={loading}
                onClick={() => void loadMatrix(zFilter)}
              />
            </div>
          </div>
        </Card>
      )}

      <Card>
        {loading && (
          <div className="mb-3">
            <div className="text-xs font-medium text-primary mb-1">Pivot verileri yükleniyor...</div>
            <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
          </div>
        )}

        {rowEntries.length === 0 || colEntries.length === 0 ? (
          <div className="py-5 text-center text-500">
            <i className="pi pi-th-large text-3xl mb-2 block" />
            <div>Bu filtre için görüntülenecek pivot verisi bulunamadı.</div>
          </div>
        ) : (
          renderGridTable(rowEntries, colEntries, layoutMode, cellLookup, false, loading)
        )}
      </Card>

      {visibleZFields.length > 0 && (
        <Card
          title="Karşılaştırma"
          subTitle="Önceki dönem verilerini salt-okunur olarak karşılaştırmak için dönem seçiniz"
        >
          <div className="grid align-items-end mb-3">
            {visibleZFields.map((zf) => {
              const opts = matrix?.zOptions?.[zf];
              if (!opts || opts.length === 0) return null;
              return (
                <div key={`cmp_${zf}`} className="col-12 md:col-4 lg:col-3 flex flex-column gap-1">
                  <label className="font-semibold text-xs uppercase text-500">
                    {fieldLabel(zf)}
                  </label>
                  <Dropdown
                    value={compareZFilter[zf] || ''}
                    options={opts}
                    optionLabel="label"
                    optionValue="value"
                    filter
                    showClear
                    placeholder={`${fieldLabel(zf)} seçiniz`}
                    className="w-full p-inputtext-sm"
                    onChange={(e) => handleCompareZChange(zf, e.value ? String(e.value) : '')}
                  />
                </div>
              );
            })}
          </div>

          {compareLoading && (
            <div className="mb-3">
              <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
            </div>
          )}

          {compareMatrix && compareModel.rowEntries.length > 0 && compareModel.colEntries.length > 0 ? (
            renderGridTable(
              compareModel.rowEntries,
              compareModel.colEntries,
              compareModel.layoutMode,
              compareModel.cellLookup,
              true,
              compareLoading
            )
          ) : (
            <div className="text-sm text-500">
              Karşılaştırma tablosunu görmek için yukarıdan bir dönem seçiniz.
            </div>
          )}
        </Card>
      )}
    </div>
  );
};
