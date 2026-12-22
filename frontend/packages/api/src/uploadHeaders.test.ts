import { describe, expect, it } from 'vitest';
import { uploadRequestHeaders } from './upload';

describe('uploadRequestHeaders', () => {
  it('sends the signed encryption header with the presigned upload', () => {
    expect(
      uploadRequestHeaders(
        { mediaId: 'm', uploadUrl: 'https://s3', expiresAt: 'x', uploadHeaders: { 'x-amz-server-side-encryption': 'AES256' } },
        'image/jpeg',
      ),
    ).toEqual({ 'Content-Type': 'image/jpeg', 'x-amz-server-side-encryption': 'AES256' });
  });

  it('ignores headers that are not x-amz-*', () => {
    expect(
      uploadRequestHeaders({ mediaId: 'm', uploadUrl: 'https://s3', expiresAt: 'x', uploadHeaders: { Authorization: 'x' } }, 'image/png'),
    ).toEqual({ 'Content-Type': 'image/png' });
    expect(uploadRequestHeaders({ mediaId: 'm', uploadUrl: 'https://s3', expiresAt: 'x' }, 'image/png')).toEqual({
      'Content-Type': 'image/png',
    });
  });
});
