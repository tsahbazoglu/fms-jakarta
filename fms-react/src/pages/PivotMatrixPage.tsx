import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Card } from 'primereact/card';
import { Button } from 'primereact/button';
import { InputText } from 'primereact/inputtext';
import { Dropdown } from 'primereact/dropdown';
import { ProgressBar } from 'primereact/progressbar';
import { Tag } from 'primereact/tag';
import { Toast } from 'primereact/toast';
import { Toolbar } from 'primereact/toolbar';
import { ApiClientError } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { FormDefinitionDto, PivotMatrixResponse } from '../api/types';

function tupleKey(doc: Record<string, unknown>, fields: string[]): string {
  return fields.map((f) => String(doc[f] ?? '')).join(' | ');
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

  const showError = (err: unknown, fallback: string) => {
    const detail = err instanceof ApiClientError ? err.message : fallback;
    toast.current?.show({ severity: 'error', summary: 'Hata', detail, life: 4000 });
  };

  const loadMatrix = useCallback(
    async (activeFilter: Record<string, string>, includeMetadata = false) => {
      if (!projectKey || !formKey) return;
      setLoading(true);
      try {
        const cleanFilter: Record<string, unknown> = {};
        for (const [k, v] of Object.entries(activeFilter)) {
          if (v.trim() !== '') {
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
            setMatrix(pivotRes.value);
            setDirtyMap(new Map());
            if (pivotRes.value.measureFields?.length > 0) {
              setSelectedMeasure((prev) =>
                pivotRes.value.measureFields.includes(prev) ? prev : pivotRes.value.measureFields[0]
              );
            }
          } else {
            showError(pivotRes.reason, 'Pivot matrisi yüklenirken bir hata oluştu.');
          }
        } else {
          const pivotRes = await fmsApi.queryPivotMatrix(projectKey, formKey, cleanFilter);
          setMatrix(pivotRes);
          setDirtyMap(new Map());
          if (pivotRes.measureFields?.length > 0) {
            setSelectedMeasure((prev) =>
              pivotRes.measureFields.includes(prev) ? prev : pivotRes.measureFields[0]
            );
          }
        }
      } catch (err) {
        showError(err, 'Pivot matrisi yüklenirken bir hata oluştu.');
      } finally {
        setLoading(false);
      }
    },
    [projectKey, formKey]
  );

  useEffect(() => {
    setZFilter({});
    void loadMatrix({}, true);
  }, [projectKey, formKey, loadMatrix]);

  const { rowKeys, colKeys, cellLookup, rowCoords, colCoords } = useMemo(() => {
    const rKeys: string[] = [];
    const cKeys: string[] = [];
    const rSet = new Set<string>();
    const cSet = new Set<string>();
    const lookup = new Map<string, Record<string, unknown>>();
    const rCoords = new Map<string, Record<string, unknown>>();
    const cCoords = new Map<string, Record<string, unknown>>();

    if (!matrix) {
      return { rowKeys: rKeys, colKeys: cKeys, cellLookup: lookup, rowCoords: rCoords, colCoords: cCoords };
    }

    const xFields = matrix.xFields || [];
    const yFields = matrix.yFields || [];

    for (const cell of matrix.cells || []) {
      const rk = yFields.length > 0 ? tupleKey(cell, yFields) : 'Tümü';
      const ck = xFields.length > 0 ? tupleKey(cell, xFields) : 'Değer';
      if (!rSet.has(rk)) {
        rSet.add(rk);
        rKeys.push(rk);
        const rc: Record<string, unknown> = {};
        for (const f of yFields) rc[f] = cell[f];
        rCoords.set(rk, rc);
      }
      if (!cSet.has(ck)) {
        cSet.add(ck);
        cKeys.push(ck);
        const cc: Record<string, unknown> = {};
        for (const f of xFields) cc[f] = cell[f];
        cCoords.set(ck, cc);
      }
      lookup.set(`${rk}@@${ck}`, cell);
    }

    return { rowKeys: rKeys, colKeys: cKeys, cellLookup: lookup, rowCoords: rCoords, colCoords: cCoords };
  }, [matrix]);

  const handleCellChange = (rk: string, ck: string, rawValue: string) => {
    if (!selectedMeasure) return;
    const coordKey = `${rk}@@${ck}`;
    const existing = dirtyMap.get(coordKey) || cellLookup.get(coordKey) || {};
    const parsed: unknown =
      rawValue.trim() !== '' && !Number.isNaN(Number(rawValue)) ? Number(rawValue) : rawValue;

    const updatedCell: Record<string, unknown> = {
      ...(rowCoords.get(rk) || {}),
      ...(colCoords.get(ck) || {}),
      ...existing,
      [selectedMeasure]: parsed,
    };

    setDirtyMap((prev) => {
      const next = new Map(prev);
      next.set(coordKey, updatedCell);
      return next;
    });
  };

  const handleSave = async () => {
    if (dirtyMap.size === 0) return;
    setSaving(true);
    try {
      const cleanFilter: Record<string, unknown> = {};
      for (const [k, v] of Object.entries(zFilter)) {
        if (v.trim() !== '') cleanFilter[k] = v.trim();
      }
      const res = await fmsApi.savePivotCells(
        projectKey,
        formKey,
        cleanFilter,
        Array.from(dirtyMap.values())
      );
      toast.current?.show({
        severity: 'success',
        summary: 'Kaydedildi',
        detail: `${res.savedCount} hücre güncellendi.`,
        life: 3000,
      });
      await loadMatrix(zFilter);
    } catch (err) {
      showError(err, 'Pivot hücreleri kaydedilirken bir hata oluştu.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <Card
      title={`Pivot: ${metadata?.title || metadata?.name || formKey}`}
      subTitle={`${projectKey} / ${formKey}`}
    >
      <Toast ref={toast} />

      {loading && (
        <div className="mb-3">
          <div className="text-xs font-medium text-primary mb-1">Pivot verileri yükleniyor...</div>
          <ProgressBar mode="indeterminate" style={{ height: '4px' }} />
        </div>
      )}

      <Toolbar
        className="mb-3"
        start={
          <div className="flex flex-wrap align-items-center gap-2">
            {(matrix?.zFields || []).map((zf) => (
              <InputText
                key={zf}
                value={zFilter[zf] || ''}
                onChange={(e) => setZFilter((prev) => ({ ...prev, [zf]: e.target.value }))}
                placeholder={`Filtre: ${zf}`}
                className="p-inputtext-sm"
              />
            ))}
            <Button
              label="Sorgula"
              icon="pi pi-search"
              size="small"
              loading={loading}
              onClick={() => void loadMatrix(zFilter)}
            />
            {(matrix?.measureFields || []).length > 1 && (
              <Dropdown
                value={selectedMeasure}
                options={matrix?.measureFields || []}
                onChange={(e) => setSelectedMeasure(e.value)}
                placeholder="Ölçüt"
              />
            )}
          </div>
        }
        end={
          <div className="flex align-items-center gap-2">
            {dirtyMap.size > 0 && (
              <Tag value={`${dirtyMap.size} değişiklik`} severity="warning" />
            )}
            <Button
              label="Kaydet"
              icon="pi pi-save"
              size="small"
              loading={saving}
              disabled={dirtyMap.size === 0}
              onClick={() => void handleSave()}
            />
            <Button
              label="Tablo Görünümü"
              icon="pi pi-table"
              severity="secondary"
              outlined
              size="small"
              onClick={() =>
                navigate(`/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`)
              }
            />
          </div>
        }
      />

      {rowKeys.length === 0 ? (
        <p className="text-600 m-0">Bu filtre için pivot hücresi bulunamadı.</p>
      ) : (
        <div className="overflow-auto border-1 surface-border border-round">
          <table className="w-full" style={{ borderCollapse: 'collapse' }}>
            <thead>
              <tr className="surface-100">
                <th className="p-2 text-left border-bottom-1 border-right-1 surface-border">
                  {(matrix?.yFields || []).join(' / ') || 'Satır'}
                </th>
                {colKeys.map((ck) => (
                  <th key={ck} className="p-2 text-left border-bottom-1 border-right-1 surface-border">
                    {ck}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rowKeys.map((rk) => (
                <tr key={rk}>
                  <td className="p-2 font-medium surface-50 border-bottom-1 border-right-1 surface-border">
                    {rk}
                  </td>
                  {colKeys.map((ck) => {
                    const coordKey = `${rk}@@${ck}`;
                    const cell = dirtyMap.get(coordKey) || cellLookup.get(coordKey);
                    const val = cell && selectedMeasure ? cell[selectedMeasure] : '';
                    const isDirty = dirtyMap.has(coordKey);
                    return (
                      <td
                        key={ck}
                        className="p-1 border-bottom-1 border-right-1 surface-border"
                        style={{ backgroundColor: isDirty ? '#fffbeb' : undefined }}
                      >
                        <InputText
                          value={val != null ? String(val) : ''}
                          onChange={(e) => handleCellChange(rk, ck, e.target.value)}
                          className="p-inputtext-sm w-full"
                        />
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
};
