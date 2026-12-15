import { useEdificeClient } from '@edifice.io/react';
import {
  Exercices,
  type ExercicesOptions,
} from '@edifice.io/exercices-frontend/lib';
import '@edifice.io/exercices-frontend/lib/style.css';
import { useContext, useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { WikiAppContext } from '~/components/WikiApp/providers/WikiAppProvider.context';
import type { ExercicesEditor } from './editSession';

/**
 * Options given to the `Exercices` extension. `surface` is declared here: the published
 * `@edifice.io/exercices-frontend` may not know it yet, and only reads it once it does.
 */
type WikiExercicesOptions = Partial<ExercicesOptions> & { surface?: string };

/**
 * Told when the editor holding the `Exercices` extension is created and destroyed: the
 * page form keeps its editor to commit or discard the exercises of the page with it.
 */
export interface ExercicesEditorListeners {
  onCreate: (editor: ExercicesEditor) => void;
  onDestroy: (editor: ExercicesEditor) => void;
}

const ACTIVITY_ID =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Print stand-in for an exercise: the player is a sandboxed iframe, which prints as a blank
 * box, so the print route shows a static card with the link to the exercise instead. A plain
 * DOM node view, built without React: nothing to load or fetch before `window.print()`.
 *
 * The link names the printed wiki as the host of the reading (`host=wiki:<id>`): an exercise
 * attached to this wiki but belonging to another one is then played with the rights and the
 * version of this wiki. The service ignores it when the exercise belongs to this wiki.
 *
 * @param label  text of the card, already translated
 * @param origin origin of the platform, for a link readable on paper
 * @param wikiId wiki holding the printed pages
 */
export function exercicePrintCard(
  label: string,
  origin: string,
  wikiId: string,
) {
  return ({ node }: { node: { attrs: Record<string, unknown> } }) => {
    const dom = document.createElement('div');
    dom.className = 'exercices-print-card border rounded p-16 my-8';
    dom.style.breakInside = 'avoid';
    const title = document.createElement('p');
    title.className = 'fw-bold mb-4';
    title.textContent = label;
    dom.append(title);
    const activityId = node.attrs.activityId;
    if (typeof activityId === 'string' && ACTIVITY_ID.test(activityId)) {
      const href = `${origin}/exercices/embed/${activityId.toLowerCase()}?host=wiki:${encodeURIComponent(wikiId)}`;
      const link = document.createElement('a');
      link.href = href;
      link.textContent = href;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      dom.append(link);
    }
    return { dom };
  };
}

/**
 * Exercises in wiki pages: the editor extension of the Exercices application, for the
 * page editor, the page reader and the print route.
 *
 * The extension does everything else: creation modal, copy on paste, results and the
 * sandboxed player. An exercise belongs to the wiki hosting it, like an attachment: the
 * Exercices service asks the wiki for the rights of each user (read the wiki to play,
 * edit it to modify the exercise and see the results), so no share is passed here.
 *
 * In `print` mode each exercise is a static card with its link
 * ({@link exercicePrintCard}). The print route needs the node all the same: without the
 * `h5p` node in its schema, TipTap drops the whole content of a page holding an exercise.
 *
 * An app embedding the Wiki (Communities) names the surface of the exercises with
 * `WikiApp`'s `exercicesSurface`; it is passed to the extension only when set, so the
 * Wiki alone counts its attempts under the surface of the wiki.
 *
 * The page form passes `listeners` to get its editor (see `useExercicesEditSession`): the
 * exercises changed during the edition stay drafts until the form commits them, once the
 * page is saved, or discards them.
 *
 * TipTap reads these options once, when the editor is created.
 *
 * @param wikiId    wiki holding the page
 * @param mode      `page` (editor and reader) or `print`
 * @param listeners told when the editor is created and destroyed, in `page` mode; keep the
 *                  same object across renders, or the extensions are built again
 */
export function useExercicesExtensions(
  wikiId: string,
  mode: 'page' | 'print' = 'page',
  listeners?: ExercicesEditorListeners,
) {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);
  const printLabel = t('wiki.exercices.print.title');
  // nullable: the print route and the tests may render without the WikiApp provider
  const surface = useContext(WikiAppContext)?.exercicesSurface;

  return useMemo(() => {
    let node = Exercices;
    if (mode === 'print') {
      node = Exercices.extend({
        addNodeView() {
          return exercicePrintCard(printLabel, window.location.origin, wikiId);
        },
      });
    } else if (listeners) {
      node = Exercices.extend({
        onCreate(event) {
          this.parent?.(event);
          listeners.onCreate(this.editor);
        },
        onDestroy(event) {
          this.parent?.(event);
          listeners.onDestroy(this.editor);
        },
      });
    }
    const options: WikiExercicesOptions = {
      application: 'wiki',
      resourceId: wikiId,
    };
    if (surface) {
      options.surface = surface;
    }
    return [node.configure(options)];
  }, [wikiId, mode, printLabel, surface, listeners]);
}
