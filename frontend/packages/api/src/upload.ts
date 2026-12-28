import { ApiClient, ApiError, seg } from './client';
import type { Media, MediaKind, PhotoSlotCode, UploadTicket } from './types';

/** Limites de carga en el cliente (el servidor vuelve a validar todo, design D5). */
export interface UploadLimits {
  maxDocumentBytes: number;
  maxPhotoBytes: number;
}

export const DEFAULT_UPLOAD_LIMITS: UploadLimits = {
  maxDocumentBytes: 10 * 1024 * 1024,
  maxPhotoBytes: 15 * 1024 * 1024,
};

/**
 * Tipos por clase de archivo (design D5 y D10): las fotos de anuncio solo JPEG y PNG, porque la copia
 * publica se recodifica con el JDK; HEIC solo para documentos de identidad, que nunca son publicos.
 */
const ALLOWED_TYPES: Record<MediaKind, readonly string[]> = {
  REGISTRY_DOCUMENT: ['application/pdf'],
  LISTING_PHOTO: ['image/jpeg', 'image/png'],
  IDENTITY_DOCUMENT: ['image/jpeg', 'image/png', 'image/heic'],
  NOTARY_DOCUMENT: ['application/pdf', 'image/jpeg', 'image/png'],
  // F2: fotos capturadas por el operador del aliado; mismas reglas que las del anuncio.
  INSPECTION_PHOTO: ['image/jpeg', 'image/png'],
  // add-servicios-carro: fotos del daño para cotizar latonería y pintura.
  SERVICE_PHOTO: ['image/jpeg', 'image/png'],
};

/** Valor para el atributo accept del input de archivo. */
export function acceptFor(kind: MediaKind): string {
  if (kind === 'REGISTRY_DOCUMENT') return 'application/pdf,.pdf';
  if (kind === 'LISTING_PHOTO' || kind === 'INSPECTION_PHOTO' || kind === 'SERVICE_PHOTO') return 'image/jpeg,image/png,.jpg,.jpeg,.png';
  if (kind === 'NOTARY_DOCUMENT') return 'application/pdf,image/jpeg,image/png,.pdf,.jpg,.jpeg,.png';
  return 'image/jpeg,image/png,image/heic,.jpg,.jpeg,.png,.heic';
}

export function maxBytesFor(kind: MediaKind, limits: UploadLimits): number {
  return kind === 'REGISTRY_DOCUMENT' || kind === 'NOTARY_DOCUMENT' ? limits.maxDocumentBytes : limits.maxPhotoBytes;
}

function startsWith(bytes: Uint8Array, signature: number[], offset = 0): boolean {
  if (bytes.length < offset + signature.length) return false;
  return signature.every((value, index) => bytes[offset + index] === value);
}

function ascii(bytes: Uint8Array, from: number, to: number): string {
  let text = '';
  for (let i = from; i < to && i < bytes.length; i += 1) {
    text += String.fromCharCode(bytes[i] ?? 0);
  }
  return text;
}

/**
 * Detecta el tipo real por la firma de contenido y no por la extension.
 * Devuelve null si no es un tipo permitido en ningun caso.
 */
export async function detectContentType(file: Blob): Promise<string | null> {
  const bytes = new Uint8Array(await file.slice(0, 16).arrayBuffer());
  if (startsWith(bytes, [0x25, 0x50, 0x44, 0x46, 0x2d])) return 'application/pdf';
  if (startsWith(bytes, [0xff, 0xd8, 0xff])) return 'image/jpeg';
  if (startsWith(bytes, [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])) return 'image/png';
  if (ascii(bytes, 4, 8) === 'ftyp') {
    const brand = ascii(bytes, 8, 12);
    if (['heic', 'heix', 'hevc', 'hevx', 'mif1', 'msf1'].includes(brand)) return 'image/heic';
  }
  return null;
}

/** Valida tipo y tamano en el cliente. Lanza ApiError con codigo traducible. */
export async function validateFile(file: File, kind: MediaKind, limits: UploadLimits): Promise<string> {
  if (file.size <= 0) {
    throw new ApiError(0, 'UPLOAD_EMPTY');
  }
  if (file.size > maxBytesFor(kind, limits)) {
    throw new ApiError(0, 'UPLOAD_TOO_LARGE');
  }
  const detected = await detectContentType(file);
  if (!detected || !ALLOWED_TYPES[kind].includes(detected)) {
    throw new ApiError(0, 'UPLOAD_TYPE_NOT_ALLOWED');
  }
  return detected;
}

/**
 * Cabeceras de la subida prefirmada: Content-Type y las que el backend firmó con la URL (cifrado en S3). Solo se
 * aceptan cabeceras x-amz-* para que una respuesta alterada no pueda agregar otras.
 */
export function uploadRequestHeaders(ticket: UploadTicket, contentType: string): Record<string, string> {
  const headers: Record<string, string> = { 'Content-Type': contentType };
  for (const [name, value] of Object.entries(ticket.uploadHeaders ?? {})) {
    if (/^x-amz-[a-z0-9-]+$/i.test(name) && typeof value === 'string') headers[name] = value;
  }
  return headers;
}

export interface UploadProgress {
  loaded: number;
  total: number;
}

export interface UploadFileInput {
  file: File;
  kind: MediaKind;
  photoSlot?: PhotoSlotCode;
  /** Cancela la subida (AbortController): termina con UPLOAD_CANCELLED y no se confirma en el servidor. */
  signal?: AbortSignal;
  /** Avance del envío del archivo al almacenamiento, en bytes. */
  onProgress?: (progress: UploadProgress) => void;
}

/** Sin avance durante este tiempo, la subida se corta: una conexión colgada no deja esperando para siempre. */
export const DEFAULT_UPLOAD_STALL_TIMEOUT_MS = 30_000;
/** Límite de toda la transferencia del archivo, aunque avance (una foto de 15 MB en una red muy lenta). */
export const DEFAULT_UPLOAD_TOTAL_TIMEOUT_MS = 10 * 60_000;

export interface UploadTimeouts {
  /** Tiempo máximo sin avance, en milisegundos (30 s por defecto; 0 lo desactiva). */
  stallTimeoutMs?: number;
  /** Tiempo máximo de la transferencia completa, en milisegundos (10 minutos por defecto; 0 lo desactiva). */
  timeoutMs?: number;
}

function cancelled(): ApiError {
  return new ApiError(0, 'UPLOAD_CANCELLED');
}

interface PutOptions extends UploadTimeouts {
  signal?: AbortSignal;
  onProgress?: (progress: UploadProgress) => void;
}

/**
 * PUT directo al almacenamiento. Va por XMLHttpRequest porque fetch no informa el avance de un envío. Termina siempre:
 * con el estado HTTP, o con UPLOAD_TIMEOUT (sin avance o límite total), UPLOAD_CANCELLED (signal) o UPLOAD_FAILED.
 */
function putFile(url: string, file: File, headers: Record<string, string>, options: PutOptions): Promise<number> {
  const stallMs = options.stallTimeoutMs ?? DEFAULT_UPLOAD_STALL_TIMEOUT_MS;
  const totalMs = options.timeoutMs ?? DEFAULT_UPLOAD_TOTAL_TIMEOUT_MS;
  const { signal, onProgress } = options;

  return new Promise<number>((resolve, reject) => {
    const request = new XMLHttpRequest();
    let ending: ApiError | null = null;
    let stallTimer: ReturnType<typeof setTimeout> | undefined;
    let totalTimer: ReturnType<typeof setTimeout> | undefined;

    const stop = (reason: ApiError) => {
      ending = ending ?? reason;
      request.abort();
    };
    const onSignal = () => stop(cancelled());
    const cleanup = () => {
      clearTimeout(stallTimer);
      clearTimeout(totalTimer);
      signal?.removeEventListener('abort', onSignal);
    };
    const armStall = () => {
      clearTimeout(stallTimer);
      if (stallMs > 0) stallTimer = setTimeout(() => stop(new ApiError(0, 'UPLOAD_TIMEOUT')), stallMs);
    };

    request.open('PUT', url);
    request.withCredentials = false;
    for (const [name, value] of Object.entries(headers)) {
      request.setRequestHeader(name, value);
    }
    request.upload.onprogress = (event) => {
      armStall();
      if (event.lengthComputable && event.total > 0) onProgress?.({ loaded: event.loaded, total: event.total });
    };
    request.onload = () => {
      cleanup();
      resolve(request.status);
    };
    request.onerror = () => {
      cleanup();
      reject(ending ?? new ApiError(0, 'UPLOAD_FAILED'));
    };
    request.onabort = () => {
      cleanup();
      reject(ending ?? new ApiError(0, 'UPLOAD_FAILED'));
    };

    if (signal?.aborted) {
      reject(cancelled());
      return;
    }
    signal?.addEventListener('abort', onSignal);
    armStall();
    if (totalMs > 0) totalTimer = setTimeout(() => stop(new ApiError(0, 'UPLOAD_TIMEOUT')), totalMs);
    request.send(file);
  });
}

/**
 * Carga en dos pasos (design D5): pide la URL prefirmada, sube el archivo con PUT
 * y confirma para que el servidor verifique firma, tamano y sha256.
 * La URL de subida no se guarda en ningun almacenamiento.
 *
 * El envío tiene límite de inactividad y límite total, informa su avance (input.onProgress) y se puede cancelar
 * (input.signal). Una subida cancelada o vencida no se confirma: el servidor descarta el boleto sin usar.
 */
export async function uploadFile(
  client: ApiClient,
  input: UploadFileInput,
  limits: UploadLimits,
  timeouts: UploadTimeouts = {},
): Promise<Media> {
  const { signal, onProgress } = input;
  const stopIfCancelled = () => {
    if (signal?.aborted) throw cancelled();
  };
  stopIfCancelled();
  const contentType = await validateFile(input.file, input.kind, limits);
  stopIfCancelled();
  const ticket = await client.post<UploadTicket>('/media/uploads', {
    kind: input.kind,
    contentType,
    sizeBytes: input.file.size,
    photoSlot: input.photoSlot,
  });
  stopIfCancelled();

  let target: URL;
  try {
    target = new URL(ticket.uploadUrl);
  } catch {
    throw new ApiError(0, 'UPLOAD_FAILED');
  }
  if (target.protocol !== 'https:' && target.protocol !== 'http:') {
    throw new ApiError(0, 'UPLOAD_FAILED');
  }

  const status = await putFile(target.toString(), input.file, uploadRequestHeaders(ticket, contentType), {
    ...timeouts,
    signal,
    onProgress,
  });
  if (status < 200 || status >= 300) {
    throw new ApiError(status, 'UPLOAD_FAILED');
  }
  onProgress?.({ loaded: input.file.size, total: input.file.size });
  stopIfCancelled();

  return client.post<Media>('/media/' + seg(ticket.mediaId) + '/confirm');
}
