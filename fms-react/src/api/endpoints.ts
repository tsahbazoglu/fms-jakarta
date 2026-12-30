import { apiRequest } from './client';
import type {
  ApiCatalogResponse,
  AttachmentItemDto,
  BrandingDto,
  BulkCopyRequestPayload,
  BulkCopyResponse,
  BulkUploadResponse,
  EmailPreviewDto,
  EmailTypeOption,
  ExportFileDto,
  FormDefinitionDto,
  FreeFormRecordDto,
  HealthResponse,
  MasakRiskDetailResponse,
  MasakRisksResponse,
  NavigationModuleDto,
  PagedRecordsDto,
  PivotMatrixResponse,
  SurveyDefinitionDto,
  UserContextDto,
  UserPreferencesDto,
} from './types';

export const fmsApi = {
  getHealth: () => apiRequest<HealthResponse>('/api/v1/health'),

  getCurrentUser: () => apiRequest<UserContextDto>('/api/v1/me'),

  getBranding: () => apiRequest<BrandingDto>('/api/v1/branding'),

  getNavigationModules: () =>
    apiRequest<NavigationModuleDto[]>('/api/v1/navigation/modules'),

  getPreferences: () => apiRequest<UserPreferencesDto>('/api/v1/preferences'),

  getPreferenceOptions: () =>
    apiRequest<Record<string, unknown>>('/api/v1/preferences/options'),

  updatePreferences: (prefs: UserPreferencesDto) =>
    apiRequest<UserPreferencesDto>('/api/v1/preferences', {
      method: 'PUT',
      body: JSON.stringify(prefs),
    }),

  getFormMetadata: (projectKey: string, formKey: string) =>
    apiRequest<FormDefinitionDto>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}`
    ),

  listFormRecords: (
    projectKey: string,
    formKey: string,
    page = 0,
    size = 20
  ) =>
    apiRequest<PagedRecordsDto>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records?skip=${page * size}&limit=${size}`
    ),

  createFormRecord: (
    projectKey: string,
    formKey: string,
    payload: Record<string, unknown>
  ) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      }
    ),

  updateFormRecord: (
    projectKey: string,
    formKey: string,
    id: string,
    payload: Record<string, unknown>
  ) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(id)}`,
      {
        method: 'PUT',
        body: JSON.stringify(payload),
      }
    ),

  deleteFormRecord: (projectKey: string, formKey: string, id: string) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(id)}`,
      {
        method: 'DELETE',
      }
    ),

  getFieldOptions: (
    projectKey: string,
    formKey: string,
    fieldKey: string,
    search = '',
    limit = 100
  ) => {
    const params = new URLSearchParams({ limit: String(limit) });
    if (search.trim()) params.set('q', search.trim());
    return apiRequest<
      { options?: Array<{ value: string; label: string }> } | Array<{ value: string; label: string }>
    >(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/fields/${encodeURIComponent(fieldKey)}/options?${params.toString()}`
    );
  },

  getApiCatalog: () => apiRequest<ApiCatalogResponse>('/api/v1/catalog'),

  // Attachments (GridFS)
  listAttachments: (projectKey: string, formKey: string, recordId: string) =>
    apiRequest<{ attachments?: AttachmentItemDto[]; items?: AttachmentItemDto[] }>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/attachments`
    ),

  uploadAttachment: (projectKey: string, formKey: string, recordId: string, file: File) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/attachments?filename=${encodeURIComponent(file.name)}`,
      {
        method: 'POST',
        headers: {
          'Content-Type': file.type || 'application/octet-stream',
        },
        body: file,
      }
    ),

  deleteAttachment: (projectKey: string, formKey: string, recordId: string, fileId: string) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/attachments/${encodeURIComponent(fileId)}`,
      { method: 'DELETE' }
    ),

  attachmentDownloadUrl: (projectKey: string, formKey: string, recordId: string, fileId: string) =>
    `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/attachments/${encodeURIComponent(fileId)}/download`,

  // Version History
  listVersions: (projectKey: string, formKey: string, recordId: string) =>
    apiRequest<{ versions?: Record<string, unknown>[]; items?: Record<string, unknown>[] }>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/versions`
    ),

  // Workflow
  getWorkflowHistory: (projectKey: string, formKey: string, recordId: string) =>
    apiRequest<{ history?: Record<string, unknown>[]; steps?: Record<string, unknown>[] }>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/workflow/history`
    ),

  transitionWorkflow: (
    projectKey: string,
    formKey: string,
    recordId: string,
    payload: { targetState: string; comment?: string }
  ) =>
    apiRequest<Record<string, unknown>>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/${encodeURIComponent(recordId)}/workflow/transition`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      }
    ),

  // Pivot Matrix
  queryPivotMatrix: (
    projectKey: string,
    formKey: string,
    zFilter?: Record<string, unknown>
  ) =>
    apiRequest<PivotMatrixResponse>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/pivot/query`,
      {
        method: 'POST',
        body: JSON.stringify({ zFilter: zFilter || {} }),
      }
    ),

  savePivotCells: (
    projectKey: string,
    formKey: string,
    zFilter: Record<string, unknown>,
    cells: Record<string, unknown>[]
  ) =>
    apiRequest<{ status: string; savedCount: number }>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/pivot/cells`,
      {
        method: 'PUT',
        body: JSON.stringify({ zFilter, cells }),
      }
    ),

  // Bulk Upload (XLSX)
  bulkUploadXlsx: (
    projectKey: string,
    formKey: string,
    file: File,
    mode: 'UPSERT' | 'INSERT' | 'UPDATE',
    matchKeys: string,
    dryRun: boolean
  ) => {
    const params = new URLSearchParams({
      mode,
      dryRun: String(dryRun),
    });
    if (matchKeys.trim()) {
      params.set('matchKeys', matchKeys.trim());
    }
    return apiRequest<BulkUploadResponse>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/bulk-upload/xlsx?${params.toString()}`,
      {
        method: 'POST',
        headers: {
          'Content-Type':
            'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        },
        body: file,
      }
    );
  },

  // Bulk Copy
  bulkCopyPeriod: (
    projectKey: string,
    formKey: string,
    payload: BulkCopyRequestPayload
  ) =>
    apiRequest<BulkCopyResponse>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/bulk-copy`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      }
    ),

  // Email Notifications
  listEmailTypes: (projectKey: string, formKey: string) =>
    apiRequest<EmailTypeOption[]>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/emails/types`
    ),

  previewEmail: (
    projectKey: string,
    formKey: string,
    emailType: string,
    record?: Record<string, unknown>
  ) =>
    apiRequest<EmailPreviewDto>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/emails/preview`,
      {
        method: 'POST',
        body: JSON.stringify({ emailType, record: record || {} }),
      }
    ),

  sendEmail: (
    projectKey: string,
    formKey: string,
    payload: { to: string; subject: string; content: string }
  ) =>
    apiRequest<{ status: string; message: string }>(
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/emails/send`,
      {
        method: 'POST',
        body: JSON.stringify(payload),
      }
    ),

  // Exports
  listExports: () => apiRequest<ExportFileDto[]>('/api/v1/exports'),

  deleteExport: (fileName: string) =>
    apiRequest<{ status: string; deletedFile: string }>(
      `/api/v1/exports/${encodeURIComponent(fileName)}`,
      { method: 'DELETE' }
    ),

  // Surveys
  getSurvey: (surveyKey: string) =>
    apiRequest<SurveyDefinitionDto>(`/api/v1/surveys/${encodeURIComponent(surveyKey)}`),

  saveSurveyAnswers: (surveyKey: string, answers: Record<string, unknown>) =>
    apiRequest<Record<string, unknown>>(`/api/v1/surveys/${encodeURIComponent(surveyKey)}`, {
      method: 'PUT',
      body: JSON.stringify(answers),
    }),

  // MASAK Risk Matrix
  listMasakRisks: () => apiRequest<MasakRisksResponse>('/api/v1/masak/risks'),

  getMasakRiskDetail: (riskCode: string) =>
    apiRequest<MasakRiskDetailResponse>(`/api/v1/masak/risks/${encodeURIComponent(riskCode)}`),

  saveMasakRisk: (riskCode: string, payload: Record<string, unknown>) =>
    apiRequest<Record<string, unknown>>(`/api/v1/masak/risks/${encodeURIComponent(riskCode)}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  // Free-Design Forms (e.g. YetkiBelgeleri.java / DayanakVarliklari.java)
  getCurrentFreeFormRecord: (projectKey: string, formKey: string) =>
    apiRequest<FreeFormRecordDto>(
      `/api/v1/free-forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/current`
    ),

  saveCurrentFreeFormRecord: (
    projectKey: string,
    formKey: string,
    payload: {
      joinId?: string;
      common: Record<string, unknown>;
      licenses: Record<string, unknown>[];
    }
  ) =>
    apiRequest<FreeFormRecordDto>(
      `/api/v1/free-forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records/current`,
      {
        method: 'PUT',
        body: JSON.stringify(payload),
      }
    ),
};
