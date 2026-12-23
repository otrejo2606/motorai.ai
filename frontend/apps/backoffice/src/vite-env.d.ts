/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_ENVIRONMENT_LABEL?: string;
  readonly VITE_API_BASE_URL?: string;
  readonly VITE_API_TIMEOUT_MS?: string;
  readonly VITE_ERROR_REPORT_URL?: string;
  readonly VITE_APP_VERSION?: string;
  readonly VITE_OIDC_AUTHORITY?: string;
  readonly VITE_OIDC_CLIENT_ID?: string;
  readonly VITE_OIDC_REDIRECT_URI?: string;
  readonly VITE_OIDC_POST_LOGOUT_REDIRECT_URI?: string;
  readonly VITE_OIDC_SCOPE?: string;
  readonly VITE_OIDC_ROLES_CLAIM?: string;
  readonly VITE_DEFAULT_COUNTRY?: string;
  readonly VITE_DEFAULT_LANGUAGE?: string;
  readonly VITE_CURRENCY?: string;
  readonly VITE_MAX_DOCUMENT_MB?: string;
  readonly VITE_MAX_PHOTO_MB?: string;
  readonly VITE_CONFIDENCE_WARNING?: string;
  readonly VITE_DNN_LOOKUP_URL?: string;
  readonly VITE_BAR_LOOKUP_URL?: string;
  readonly VITE_SIGNATURE_LOOKUP_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
