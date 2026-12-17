import { renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useDuration } from './useDuration';

/**
 * Mock translations: `t` returns the default value passed by the hook,
 * so assertions don't depend on the i18n bundles.
 */
vi.mock('@edifice.io/react', () => ({
  useEdificeClient: () => ({ appCode: 'wiki' }),
}));

vi.mock('react-i18next', () => ({
  useTranslation: () => ({
    t: (_key: string, defaultValue: string) => defaultValue,
  }),
}));

describe('useDuration hook', () => {
  const {
    result: {
      current: { formatMinutes },
    },
  } = renderHook(() => useDuration());

  it.each([
    [45, '45 minutes'],
    [60, '1 heure'],
    [90, '1 heure 30 minutes'],
    [120, '2 heures'],
    [150, '2 heures 30 minutes'],
  ])('formats %i minutes as "%s"', (totalMinutes, expected) => {
    expect(formatMinutes(totalMinutes)).toBe(expected);
  });

  it('returns an empty string for 0 minutes', () => {
    expect(formatMinutes(0)).toBe('');
  });
});
