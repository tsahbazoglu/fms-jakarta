import React, { useEffect, useMemo, useState } from 'react';
import { Dropdown } from 'primereact/dropdown';
import { InputSwitch } from 'primereact/inputswitch';
import { InputText } from 'primereact/inputtext';
import { fmsApi } from '../api/endpoints';
import type { FormFieldDto } from '../api/types';

interface Props {
  projectKey: string;
  formKey: string;
  field: FormFieldDto;
  value: string;
  displayLabel?: string;
  onChange: (nextValue: string) => void;
}

interface SelectOption {
  value: string;
  label: string;
}

export const DynamicFieldInput: React.FC<Props> = ({
  projectKey,
  formKey,
  field,
  value,
  displayLabel,
  onChange,
}) => {
  const isReadonly = Boolean(field.readonly || field.readOnly);
  const compType = (field.componentType || '').toLowerCase();
  const hasDbLookup = Boolean(field.lookupCollection);
  const hasStaticOptions = Boolean(field.staticOptions && Object.keys(field.staticOptions).length > 0);
  const isBoolean = compType.includes('boolean') || compType.includes('checkbox');

  const [remoteOptions, setRemoteOptions] = useState<SelectOption[]>([]);
  const [loadingOpts, setLoadingOpts] = useState(false);

  useEffect(() => {
    if (!hasDbLookup || isReadonly) return;
    let cancelled = false;
    setLoadingOpts(true);
    void fmsApi
      .getFieldOptions(projectKey, formKey, field.key)
      .then((res) => {
        if (cancelled) return;
        const list = Array.isArray(res) ? res : res?.options || [];
        setRemoteOptions(
          list
            .filter((o) => o && o.value != null)
            .map((o) => ({ value: String(o.value), label: String(o.label ?? o.value) }))
        );
      })
      .catch(() => {
        if (!cancelled) setRemoteOptions([]);
      })
      .finally(() => {
        if (!cancelled) setLoadingOpts(false);
      });
    return () => {
      cancelled = true;
    };
  }, [hasDbLookup, isReadonly, projectKey, formKey, field.key]);

  const staticOptionList = useMemo<SelectOption[]>(() => {
    if (!field.staticOptions) return [];
    return Object.entries(field.staticOptions).map(([k, v]) => ({ value: k, label: v }));
  }, [field.staticOptions]);

  const mergedLookupOptions = useMemo<SelectOption[]>(() => {
    const list = [...remoteOptions];
    if (value && !list.some((o) => o.value === value)) {
      list.unshift({ value, label: displayLabel || value });
    }
    return list;
  }, [remoteOptions, value, displayLabel]);

  if (isReadonly) {
    return (
      <InputText
        id={`fld_${field.key}`}
        value={displayLabel || value}
        disabled
        className="w-full"
      />
    );
  }

  if (isBoolean) {
    const checked = value === 'true' || value === '1';
    return (
      <div className="flex align-items-center gap-2 pt-1">
        <InputSwitch
          inputId={`fld_${field.key}`}
          checked={checked}
          onChange={(e) => onChange(e.value ? 'true' : 'false')}
        />
        <span className="text-sm text-700">{checked ? 'Evet' : 'Hayır'}</span>
      </div>
    );
  }

  if (hasStaticOptions) {
    return (
      <Dropdown
        inputId={`fld_${field.key}`}
        value={value || null}
        options={staticOptionList}
        optionLabel="label"
        optionValue="value"
        onChange={(e) => onChange(e.value != null ? String(e.value) : '')}
        placeholder="Seçiniz..."
        showClear={!field.required}
        filter
        className="w-full"
      />
    );
  }

  if (hasDbLookup) {
    return (
      <Dropdown
        inputId={`fld_${field.key}`}
        value={value || null}
        options={mergedLookupOptions}
        optionLabel="label"
        optionValue="value"
        loading={loadingOpts}
        onChange={(e) => onChange(e.value != null ? String(e.value) : '')}
        placeholder={displayLabel || 'Seçiniz...'}
        showClear={!field.required}
        filter
        className="w-full"
      />
    );
  }

  return (
    <InputText
      id={`fld_${field.key}`}
      value={displayLabel && /^[a-f0-9]{24}$/i.test(value) ? displayLabel : value}
      className="w-full"
      onChange={(e) => onChange(e.target.value)}
    />
  );
};
