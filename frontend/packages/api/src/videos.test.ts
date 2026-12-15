import { describe, expect, it } from 'vitest';
import { isVideoWorking, pickRecordingType, socialVideoActions } from './videos';
import type { SocialVideoScene } from './types';

const scene = (index: number, recorded: boolean): SocialVideoScene =>
  ({ index, type: 'hook', tag: null, say: 'Hola', caption: 'Hola', recorded });

describe('videos para redes', () => {
  it('no deja generar un video con voz grabada si falta alguna escena', () => {
    const actions = socialVideoActions({ status: 'DRAFT', voice: 'RECORDED', scenes: [scene(0, true), scene(1, false)] });
    expect(actions.canRender).toBe(false);
    expect(actions.missing).toEqual([1]);
  });

  it('con voz generada se puede generar de una vez', () => {
    expect(socialVideoActions({ status: 'DRAFT', voice: 'SYNTHETIC', scenes: [scene(0, false)] }).canRender).toBe(true);
  });

  it('mientras se genera no se edita', () => {
    const actions = socialVideoActions({ status: 'RENDERING', voice: 'SYNTHETIC', scenes: [scene(0, false)] });
    expect(actions.editable).toBe(false);
    expect(actions.canRender).toBe(false);
    expect(isVideoWorking('QUEUED')).toBe(true);
    expect(isVideoWorking('READY')).toBe(false);
  });

  it('elige el formato de grabación que el navegador soporta', () => {
    expect(pickRecordingType((type) => type === 'audio/mp4')).toBe('audio/mp4');
    expect(pickRecordingType((type) => type.startsWith('audio/webm'))).toBe('audio/webm;codecs=opus');
    expect(pickRecordingType(() => false)).toBeNull();
  });
});

describe('voz encima del video', () => {
  it('ubica la escena por segundo según los tiempos del video', async () => {
    const { sceneAt } = await import('./videos');
    expect(sceneAt([3, 5, 2], 0)).toBe(0);
    expect(sceneAt([3, 5, 2], 3)).toBe(1);
    expect(sceneAt([3, 5, 2], 9.9)).toBe(2);
    expect(sceneAt([3, 5, 2], 50)).toBe(2);
    expect(sceneAt([], 1)).toBe(0);
  });

  it('con voz encima no faltan grabaciones', async () => {
    const { socialVideoActions } = await import('./videos');
    const scenes = [{ index: 0, type: 'hook', tag: null, say: 'a', caption: 'a', recorded: false }];
    expect(socialVideoActions({ status: 'DRAFT', voice: 'RECORDED', scenes }).missing).toEqual([0]);
    expect(socialVideoActions({ status: 'DRAFT', voice: 'RECORDED', scenes, overdubbed: true }).canRender).toBe(true);
  });
});
