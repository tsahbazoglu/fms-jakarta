import { apiRequest } from './client';
import type {
  ApiCatalogResponse,
  BrandingDto,
  FormDefinitionDto,
  HealthResponse,
  NavigationModuleDto,
  PagedRecordsDto,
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
      `/api/v1/forms/${encodeURIComponent(projectKey)}/${encodeURIComponent(formKey)}/records?page=${page}&size=${size}`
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

  getApiCatalog: () => apiRequest<ApiCatalogResponse>('/api/v1/catalog'),
};
