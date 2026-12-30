/**
 * Maps FMS form {@code dimension} and {@code formType} to the corresponding React route,
 * matching {@code MainFrame.java}'s exact dispatch table:
 * - {@code formType === 'masakRisk'} -> {@code /masak}
 * - {@code dimension === 3} -> {@code /surveys/:surveyKey} (4D Survey)
 * - {@code dimension === 2 || formType === 'simplePivot'} -> {@code /pivot/:projectKey/:formKey} (Pivot Matrix)
 * - {@code dimension === 0} -> {@code /page/:projectKey/:formKey} (1D Single-Record Page)
 * - {@code dimension === 1} (default) -> {@code /forms/:projectKey/:formKey} (2D Table)
 */
export function resolveFormRoute(
  projectKey: string,
  formKey: string,
  dimension?: number | string | null,
  formType?: string | null
): string {
  if (formType === 'masakRisk') {
    return '/masak';
  }
  if (formType === 'YetkiBelgeleri.java' || formType === 'DayanakVarliklari.java') {
    return `/free-forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
  }
  const dimNum = typeof dimension === 'number' ? dimension : dimension != null ? Number(dimension) : null;
  if (dimNum === 3) {
    return `/surveys/${encodeURIComponent(formKey)}`;
  }
  if (dimNum === 2 || formType === 'simplePivot') {
    return `/pivot/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
  }
  if (dimNum === 0) {
    return `/page/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
  }
  return `/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`;
}

export function resolveFormIcon(dimension?: number | string | null, formType?: string | null): string {
  if (formType === 'masakRisk') return 'pi pi-shield';
  if (formType === 'YetkiBelgeleri.java' || formType === 'DayanakVarliklari.java') return 'pi pi-verified';
  const dimNum = typeof dimension === 'number' ? dimension : dimension != null ? Number(dimension) : null;
  if (dimNum === 3) return 'pi pi-list-check';
  if (dimNum === 2 || formType === 'simplePivot') return 'pi pi-th-large';
  if (dimNum === 0) return 'pi pi-id-card';
  return 'pi pi-table';
}
