import { renderHook } from '@testing-library/react';
import { wrapper } from '~/mocks/setup';
import { queryClient } from '~/providers';
import { wikiQueryOptions } from '~/services';
import { useExercicesExtensions } from './useExercicesExtensions';

const WIKI_ID = 'wiki-exercices-1';
const RIGHTS = ['creator:owner-1', 'group:group-1:read', 'user:user-2:contrib'];

describe('useExercicesExtensions', () => {
  beforeEach(() => {
    // As the loader of the id/:wikiId route does before the page renders.
    queryClient.setQueryData(wikiQueryOptions.findOne(WIKI_ID).queryKey, {
      _id: WIKI_ID,
      title: 'Wiki',
      rights: RIGHTS,
      pages: [],
    } as never);
  });

  afterEach(() => {
    queryClient.removeQueries({
      queryKey: wikiQueryOptions.findOne(WIKI_ID).queryKey,
    });
  });

  test('configures the Exercices node with the wiki and its rights', () => {
    const { result } = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper,
    });

    expect(result.current).toHaveLength(1);
    const [extension] = result.current;
    expect(extension.name).toBe('h5p');
    expect(extension.options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
      shares: RIGHTS,
    });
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
