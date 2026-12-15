import {
  commitExercices,
  ERROR_KEYS,
  ExercicesEditorDestroyedError,
  type RefusedExercice,
} from '@edifice.io/exercices-frontend/lib';
import { createStore, useStore } from 'zustand';

/**
 * Edit session of the exercises of a page (Exercices, docs/etude/brouillons-edition.md).
 *
 * While a page is edited, what is done to its exercises (creation, import, copy, change,
 * removal of a block) stays a draft of the session of the page editor. The Wiki commits the
 * session once the page is saved, and discards it when the edition is cancelled
 * (`useExercicesEditSession`); closing the tab discards it too, through the extension. Once
 * a commit is asked, the library erases nothing more: what the commit left waits for a
 * retry, or the expiry of the session on the server.
 *
 * The save goes through a route action, and the redirection that follows destroys the
 * editor, with its session: the page form registers its editor here
 * ({@link registerPageEditor}), and the action commits the session before redirecting
 * ({@link commitPageExercices}), while the editor is still alive.
 */

/** TipTap editor holding the `Exercices` extension. */
export type ExercicesEditor = Parameters<typeof commitExercices>[0];

/** Outcome of a commit that did not commit everything, shown to the user. */
export interface CommitOutcome {
  /**
   * The commit did not reach the Exercices service, or the service was already committing
   * the session: nothing was committed, the session is kept for a retry.
   */
  failed: boolean;
  /**
   * The editor was destroyed before its commit: its session is lost with it, nothing was
   * committed and nothing can be (the library's `ExercicesEditorDestroyedError`).
   */
  lost: boolean;
  /** Exercises refused for now (`retryable`): a retry may commit them. */
  pending: RefusedExercice[];
  /**
   * Exercises refused for good, conflicts aside (`activity.hosted`,
   * `user.insufficient_rights`, `activity.not_found`…): a retry would be refused the same.
   */
  rejected: RefusedExercice[];
  /** Exercises changed meanwhile by someone else, whose commit won: their draft is dropped. */
  conflicts: RefusedExercice[];
  /** A new commit may commit what is left: « Réessayer » is offered. */
  retryable: boolean;
}

interface State {
  /** Editor of the page form, while it is mounted. */
  editor: ExercicesEditor | null;
  /** What the last commit left, while the save waits for the user. */
  outcome: CommitOutcome | null;
  /** A retry is running. */
  retrying: boolean;
}

const store = createStore<State>()(() => ({
  editor: null,
  outcome: null,
  retrying: false,
}));

/** Ends the wait of the save, once the user has read the outcome. */
let releaseSave: (() => void) | null = null;

/**
 * Registers the editor of the page form; returns the function that unregisters it.
 * Unregistering an editor that is no longer the registered one does nothing; unregistering
 * the editor of a save that waits for the user ends the wait (the form is gone, the
 * navigation that left it has replaced the save).
 */
export function registerPageEditor(editor: ExercicesEditor): () => void {
  store.setState({ editor });
  return () => {
    if (store.getState().editor !== editor) return;
    store.setState({ editor: null });
    if (releaseSave) continueAfterCommit();
  };
}

/** An outcome with nothing to tell, before its fields are set. */
const nothingLeft: Omit<CommitOutcome, 'retryable'> = {
  failed: false,
  lost: false,
  pending: [],
  rejected: [],
  conflicts: [],
};

async function runCommit(
  editor: ExercicesEditor,
): Promise<CommitOutcome | null> {
  try {
    const { refused, retryable } = await commitExercices(editor);
    if (refused.length === 0) return null;
    const isConflict = ({ errorKey }: RefusedExercice) =>
      errorKey === ERROR_KEYS.ACTIVITY_VERSION_CONFLICT;
    return {
      ...nothingLeft,
      pending: refused.filter((refusal) => refusal.retryable),
      rejected: refused.filter(
        (refusal) => !refusal.retryable && !isConflict(refusal),
      ),
      conflicts: refused.filter(isConflict),
      retryable,
    };
  } catch (error) {
    if (error instanceof ExercicesEditorDestroyedError) {
      // the form went away before its commit: a retry would fail the same
      console.error(
        '[wiki] exercises of the page lost with its editor:',
        error,
      );
      return { ...nothingLeft, lost: true, retryable: false };
    }
    // network failure or session busy (409 edit_session.busy): the session is kept
    console.error('[wiki] exercises of the page not committed:', error);
    return { ...nothingLeft, failed: true, retryable: true };
  }
}

/**
 * Commits the exercises of the page form, once the page is saved; called by the route
 * actions that save a page, before they redirect. Without a registered editor (no
 * `Exercices` extension in the form), nothing to do.
 *
 * When something is left, the outcome is shown to the user ({@link useCommitOutcome}) and
 * the returned promise waits until the user retries successfully or goes on
 * ({@link continueAfterCommit}). It never rejects: the page is saved whatever happens to
 * its exercises.
 */
export async function commitPageExercices(): Promise<void> {
  const { editor } = store.getState();
  if (!editor) return;
  const outcome = await runCommit(editor);
  if (!outcome) return;
  return new Promise<void>((resolve) => {
    releaseSave = resolve;
    store.setState({ outcome, retrying: false });
  });
}

/** Ends the wait of the save: the action redirects to the saved page. */
export function continueAfterCommit(): void {
  store.setState({ outcome: null, retrying: false });
  releaseSave?.();
  releaseSave = null;
}

/**
 * Commits again what the last commit left. Done when everything is committed; otherwise the
 * new outcome replaces the previous one.
 */
export async function retryPageExercices(): Promise<void> {
  const { editor, outcome, retrying } = store.getState();
  if (!editor || !outcome?.retryable || retrying) return;
  store.setState({ retrying: true });
  const next = await runCommit(editor);
  if (next) store.setState({ outcome: next, retrying: false });
  else continueAfterCommit();
}

/** What the last commit left, while the save waits for the user. */
export const useCommitOutcome = () => useStore(store, (state) => state.outcome);

/** A retry of the commit is running. */
export const useCommitRetrying = () =>
  useStore(store, (state) => state.retrying);
