import { Exercices } from '@edifice.io/exercices-frontend/lib';
import '@edifice.io/exercices-frontend/lib/style.css';
import { useMemo } from 'react';
import { useGetWiki } from '~/services';

/**
 * Exercises in wiki pages: the editor extension of the Exercices application, for the
 * page editor and the page reader.
 *
 * The extension does everything else: creation modal, copy on paste, sharing, results
 * and the sandboxed player. Each exercise created, copied or imported in a page of this
 * wiki gets the shares of the wiki (its Edifice rights); from then on, the Exercices
 * service holds the rights of the exercise on its own.
 *
 * TipTap reads these options once, when the editor is created: by then the wiki is in
 * the query cache, loaded by the `id/:wikiId` route.
 *
 * @param wikiId wiki holding the page
 */
export function useExercicesExtensions(wikiId: string) {
  const { data: wiki } = useGetWiki(wikiId);
  const shares = wiki?.rights;

  return useMemo(
    () => [
      Exercices.configure({
        application: 'wiki',
        resourceId: wikiId,
        shares,
      }),
    ],
    [wikiId, shares],
  );
}
