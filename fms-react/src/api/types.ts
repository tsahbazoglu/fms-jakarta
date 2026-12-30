export interface ApiErrorResponse {
  status: number;
  error: string;
  message: string;
  path?: string;
  timestamp?: string;
}

export interface HealthResponse {
  status: string;
  module: string;
  apiVersion: string;
  timestamp: string;
}

export interface UserContextDto {
  username: string;
  email?: string | null;
  companyId?: string | null;
  tenant?: string | null;
  memberId?: string | null;
  memberName?: string | null;
  memberType?: string | null;
  displayName?: string | null;
  roles: string[];
}

export interface BrandingDto {
  title?: string;
  titleAcronym?: string;
  copyright?: string;
  logoLarge?: string;
  logoSmall?: string;
  icon?: string;
  welcomeContent?: string;
}

export interface NavigationFormItem {
  formKey: string;
  projectKey?: string;
  value?: string;
  label?: string;
  rawLabel?: string;
  formCode?: string;
  dimension?: number | null;
  formType?: string | null;
}

export interface NavigationModuleDto {
  moduleKey: string;
  projectKey?: string;
  name?: string;
  rawName?: string;
  menuOrder?: number;
  forms?: NavigationFormItem[];
}

export interface FormFieldDto {
  key: string;
  name?: string;
  rawName?: string;
  shortName?: string;
  componentType?: string;
  required?: boolean;
  readonly?: boolean;
  readOnly?: boolean;
  rendered?: boolean;
  order?: number;
  lookupDb?: string | null;
  lookupCollection?: string | null;
  lookupViewFields?: string[] | null;
  staticOptions?: Record<string, string> | null;
}

export interface FormDefinitionDto {
  projectKey?: string;
  formKey?: string;
  name?: string;
  title?: string;
  dimension?: number | null;
  formType?: string | null;
  userNote?: string | null;
  db?: string;
  table?: string;
  versionCollection?: string;
  fields?: FormFieldDto[];
  actions?: Record<string, unknown>;
}

export interface PagedRecordsDto {
  items: Record<string, unknown>[];
  total: number;
  page: number;
  size: number;
}

export interface UserPreferencesDto {
  theme?: string;
  menuMode?: string;
  inputStyle?: string;
  darkMode?: boolean;
  locale?: string;
}

export interface ApiCatalogEndpoint {
  method: string;
  path: string;
  consumes: string;
  produces: string;
  handler: string;
}

export interface ApiCatalogResponse {
  applicationPath: string;
  count: number;
  endpoints: ApiCatalogEndpoint[];
}

export interface AttachmentItemDto {
  id?: string;
  fileId?: string;
  filename?: string;
  length?: number;
  uploadDate?: string;
  contentType?: string;
}

export interface PivotAxisOption {
  value: string;
  label: string;
  code?: string;
  readonly?: boolean;
}

export interface PivotMatrixResponse {
  formKey: string;
  xFields: string[];
  yFields: string[];
  zFields: string[];
  measureFields: string[];
  xMeasures?: string[];
  yMeasures?: string[];
  xDimensions?: string[];
  yDimensions?: string[];
  effectiveZFilter?: Record<string, unknown>;
  zOptions?: Record<string, PivotAxisOption[]>;
  xOptions?: Record<string, PivotAxisOption[]>;
  yOptions?: Record<string, PivotAxisOption[]>;
  totalCells: number;
  cells: Record<string, unknown>[];
}

export interface BulkUploadResponse {
  status?: string;
  totalRows?: number;
  insertedCount?: number;
  updatedCount?: number;
  skippedCount?: number;
  dryRun?: boolean;
  message?: string;
}

export interface BulkCopyRequestPayload {
  periodDb: string;
  periodCollection: string;
  loginFkField: string;
  sourcePeriod: string;
  targetPeriod: string;
}

export interface BulkCopyResponse {
  status: string;
  copiedCount: number;
  skippedCount: number;
  message: string;
}

export interface EmailTypeOption {
  value: string;
  label: string;
}

export interface EmailPreviewDto {
  to?: string;
  subject?: string;
  content?: string;
  deadline?: string | null;
  hasAttachment?: boolean;
}

export interface ExportFileDto {
  fileName: string;
  sizeBytes?: number;
  lastModified?: string;
  downloadUrl?: string;
}

export interface SurveyQuestionDto {
  key?: string;
  id?: string;
  label?: string;
  question?: string;
  type?: string;
  options?: string[];
}

export interface SurveyDefinitionDto {
  surveyKey: string;
  title?: string;
  description?: string;
  questions?: SurveyQuestionDto[];
  answers?: Record<string, unknown>;
}

export interface MasakRiskItemDto {
  code: string;
  description: string;
  categoryHeader: boolean;
  submitted: boolean;
}

export interface MasakRisksResponse {
  submittedCount: number;
  totalRequired: number;
  completed: boolean;
  risks: MasakRiskItemDto[];
}

export interface MasakRiskDetailResponse {
  riskCode: string;
  submitted: boolean;
  data?: Record<string, unknown> | null;
}

export interface FreeFormLicenseRow {
  licenseCode: string;
  licenseName: string;
  orderno?: number;
  style?: string;
  in?: boolean;
  out?: boolean;
  inout?: boolean;
  renderedIn?: boolean;
  renderedOut?: boolean;
  readonlyIn?: boolean;
  readonlyOut?: boolean;
  saveToDb?: boolean;
  [key: string]: unknown;
}

export interface FreeFormRecordDto {
  id?: string | null;
  projectKey?: string;
  formKey?: string;
  renderedInOut?: boolean;
  common?: Record<string, unknown>;
  licenses?: FreeFormLicenseRow[];
}
