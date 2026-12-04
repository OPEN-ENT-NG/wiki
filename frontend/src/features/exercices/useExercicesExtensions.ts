import { Exercices } from '@edifice.io/exercices-frontend/lib';
import '@edifice.io/exercices-frontend/lib/style.css';
import { useMemo } from 'react';

/**
 * Exercises in wiki pages: the editor extension of the Exercices application, for the
 * page editor and the page reader.
 *
 * The extension does everything else: creation modal, copy on paste, results and the
 * sandboxed player. An exercise belongs to the wiki hosting it, like an attachment: the
 * Exercices service asks the wiki for the rights of each user (read the wiki to play,
 * edit it to modify the exercise and see the results), so no share is passed here.
 *
 * TipTap reads these options once, when the editor is created.
 *
 * @param wikiId wiki holding the page
 */
export function useExercicesExtensions(wikiId: string) {
  return useMemo(
    () => [
      Exercices.configure({
        application: 'wiki',
        resourceId: wikiId,
      }),
    ],
    [wikiId],
  );
}
