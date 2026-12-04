import { renderHook } from '@testing-library/react';
import { wrapper } from '~/mocks/setup';
import { useExercicesExtensions } from './useExercicesExtensions';

const WIKI_ID = 'wiki-exercices-1';

describe('useExercicesExtensions', () => {
  test('configures the Exercices node with the wiki, without shares', () => {
    const { result } = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper,
    });

    expect(result.current).toHaveLength(1);
    const [extension] = result.current;
    expect(extension.name).toBe('h5p');
    expect(extension.options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
    });
    // the wiki gives no shares: the Exercices service asks it for the rights
    expect(Reflect.get(extension.options, 'shares')).toBeUndefined();
  });

  test('keeps the same extensions across renders of the same wiki', () => {
    const { result, rerender } = renderHook(
      () => useExercicesExtensions(WIKI_ID),
      { wrapper },
    );
    const first = result.current;

    rerender();

    expect(result.current).toBe(first);
  });
});
