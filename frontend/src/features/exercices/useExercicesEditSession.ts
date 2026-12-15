import {
  discardExercices,
  hasExercicesChanges,
} from '@edifice.io/exercices-frontend/lib';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { type ExercicesEditor, registerPageEditor } from './editSession';
import type { ExercicesEditorListeners } from './useExercicesExtensions';

/**
 * Edit session of the exercises of the page form (see `editSession`).
 *
 * Captures the editor of the form through the `Exercices` extension (`listeners`, given to
 * `useExercicesExtensions`), registers it for the route actions that save the page, and
 * follows its changes: `hasChanges` is true once an exercise change is kept in the session,
 * even when the text of the page has not changed. Without the extension, no editor: no
 * change, and `discard` does nothing.
 */
export function useExercicesEditSession() {
  const [editor, setEditor] = useState<ExercicesEditor | null>(null);
  const [hasChanges, setHasChanges] = useState(false);

  const listeners = useMemo<ExercicesEditorListeners>(
    () => ({
      onCreate: setEditor,
      onDestroy: (destroyed) =>
        setEditor((current) => (current === destroyed ? null : current)),
    }),
    [],
  );

  useEffect(() => (editor ? registerPageEditor(editor) : undefined), [editor]);

  useEffect(() => {
    if (!editor) return;
    // the extension signals each change of the session by a transaction, even when the
    // document does not change
    const update = () => setHasChanges(hasExercicesChanges(editor));
    update();
    editor.on('transaction', update);
    return () => {
      editor.off('transaction', update);
    };
  }, [editor]);

  /**
   * Discards the exercise changes of the form, when its edition is cancelled. Never rejects;
   * erases nothing once the page is saved (the library keeps what its commit left).
   */
  const discard = useCallback(() => {
    if (editor) void discardExercices(editor);
  }, [editor]);

  return { listeners, hasChanges: !!editor && hasChanges, discard };
}
