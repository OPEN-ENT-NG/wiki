import { ExercicesEditorDestroyedError } from '@edifice.io/exercices-frontend/lib';
import type { ReactElement } from 'react';
import { createPortal } from 'react-dom';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import {
  commitPageExercices,
  continueAfterCommit,
} from '~/features/exercices/editSession';
import { act, render, screen, waitFor, within } from '~/mocks/setup';
import { Page } from '~/models';
import { queryClient } from '~/providers';
import { wikiQueryOptions } from '~/services';
import { FormPage } from './FormPage';

const WIKI_ID = 'wiki-form-1';
const PAGE: Page = {
  _id: 'page-form-1',
  title: 'A page with an exercise',
  content: '<p>An exercise</p>',
  isVisible: true,
} as Page;

/** Stand-in for the TipTap editor: the form only listens to its transactions. */
const anEditor = () => {
  const listeners = new Set<() => void>();
  return {
    on: (_event: string, listener: () => void) => listeners.add(listener),
    off: (_event: string, listener: () => void) => listeners.delete(listener),
    /** A transaction, like the one the extension dispatches on a session change. */
    transaction: () => listeners.forEach((listener) => listener()),
  };
};

const mocks = vi.hoisted(() => ({
  editorProps: vi.fn(),
  submit: vi.fn(),
  /** Editor created by the extension, or none when it is not created. */
  editor: null as null | ReturnType<typeof anEditor>,
  hasExercicesChanges: vi.fn(),
  commitExercices: vi.fn(),
  discardExercices: vi.fn(),
}));

/**
 * The page editor, with a modal of the Exercices extension open: the extension renders it
 * from the editor, in a portal, with its own form. When `mocks.editor` is set, the editor
 * is created and destroyed with the component, and tells the Exercices node, as TipTap does.
 */
vi.mock('@edifice.io/react/editor', async () => {
  const { useEffect } = await import('react');
  type Hook = (this: unknown, event: unknown) => void;
  type Node = { config: { onCreate?: Hook; onDestroy?: Hook } };
  return {
    Editor: (props: { extensions?: Node[] }) => {
      mocks.editorProps(props);
      useEffect(() => {
        const editor = mocks.editor;
        const node = props.extensions?.[0];
        if (!editor || !node) return;
        const context = { editor, parent: undefined };
        node.config.onCreate?.call(context, { editor });
        return () => node.config.onDestroy?.call(context, { editor });
        // eslint-disable-next-line react-hooks/exhaustive-deps
      }, []);
      return createPortal(
        <form
          aria-label="exercise"
          onSubmit={(event) => event.preventDefault()}
        >
          <button type="submit">create the exercise</button>
        </form>,
        document.body,
      );
    },
  };
});

vi.mock('@edifice.io/exercices-frontend/lib', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  hasExercicesChanges: mocks.hasExercicesChanges,
  commitExercices: mocks.commitExercices,
  discardExercices: mocks.discardExercices,
}));

vi.mock('react-router-dom', async () => {
  const router =
    await vi.importActual<typeof import('react-router-dom')>(
      'react-router-dom',
    );
  return { ...router, useSubmit: () => mocks.submit };
});

const renderRoutes = (element: ReactElement, initialEntry: string) => {
  const router = createMemoryRouter(
    [
      { path: '/id/:wikiId/page/create', element },
      { path: '/id/:wikiId/page/:pageId/edit', element },
      { path: '/id/:wikiId/page/:pageId', element: <p>the saved page</p> },
    ],
    { initialEntries: [initialEntry] },
  );
  return render(<RouterProvider router={router} />);
};

const renderFormPage = () =>
  renderRoutes(<FormPage />, `/id/${WIKI_ID}/page/create`);

const renderEditForm = () =>
  renderRoutes(
    <FormPage page={PAGE} />,
    `/id/${WIKI_ID}/page/${PAGE._id}/edit`,
  );

const saveButton = () =>
  within(document.getElementById('pageForm')!)
    .getAllByRole('button')
    .find((button) => button.getAttribute('type') === 'submit')!;

describe('FormPage', () => {
  beforeEach(() => {
    // As the loader of the id/:wikiId route does before the page renders.
    queryClient.setQueryData(wikiQueryOptions.findOne(WIKI_ID).queryKey, {
      _id: WIKI_ID,
      title: 'Wiki',
      rights: ['creator:owner-1', 'group:group-1:read'],
      pages: [PAGE],
    } as never);
    mocks.editor = null;
    mocks.hasExercicesChanges.mockReturnValue(false);
    mocks.discardExercices.mockResolvedValue(undefined);
  });

  afterEach(() => {
    act(() => continueAfterCommit());
    queryClient.removeQueries({
      queryKey: wikiQueryOptions.findOne(WIKI_ID).queryKey,
    });
    vi.clearAllMocks();
    vi.restoreAllMocks();
  });

  test('gives the Exercices extension of the wiki to the page editor', async () => {
    renderFormPage();
    await screen.findByRole('form', { name: 'exercise' });

    const { extensions } = mocks.editorProps.mock.lastCall![0];
    expect(extensions).toHaveLength(1);
    expect(extensions[0].name).toBe('h5p');
    expect(extensions[0].options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
    });
    // the rights of the wiki stay in the wiki: the Exercices service asks for them
    expect(Reflect.get(extensions[0].options, 'shares')).toBeUndefined();
  });

  test('does not save the page when a form of the extension is submitted', async () => {
    const { user } = renderFormPage();
    const [title] = await screen.findAllByRole('textbox');
    await user.type(title, 'A page with an exercise');

    await user.click(
      screen.getByRole('button', { name: 'create the exercise' }),
    );
    expect(mocks.submit).not.toHaveBeenCalled();

    // The page form itself still saves the page.
    await user.click(saveButton());
    expect(mocks.submit).toHaveBeenCalledTimes(1);
  });

  describe('edit session of the exercises', () => {
    test('an exercise-only change makes the page savable', async () => {
      const editor = anEditor();
      mocks.editor = editor;
      const { user } = renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      expect(saveButton()).toBeDisabled();

      mocks.hasExercicesChanges.mockReturnValue(true);
      act(() => editor.transaction());

      await waitFor(() => expect(saveButton()).toBeEnabled());
      expect(mocks.hasExercicesChanges).toHaveBeenLastCalledWith(editor);
      await user.click(saveButton());
      expect(mocks.submit).toHaveBeenCalledTimes(1);
    });

    test('« Annuler » asks before leaving exercise-only changes, and discards them once confirmed', async () => {
      const editor = anEditor();
      mocks.editor = editor;
      mocks.hasExercicesChanges.mockReturnValue(true);
      const { user } = renderEditForm();
      await waitFor(() => expect(saveButton()).toBeEnabled());

      await user.click(
        screen.getByRole('button', { name: 'wiki.editform.cancel' }),
      );
      const confirm = await screen.findByRole('button', {
        name: 'wiki.page.edit.cancel.button.cancel',
      });
      expect(mocks.discardExercices).not.toHaveBeenCalled();

      await user.click(confirm);

      expect(mocks.discardExercices).toHaveBeenCalledWith(editor);
      expect(await screen.findByText('the saved page')).toBeInTheDocument();
    });

    test('going back to the form from the confirmation keeps the exercise changes', async () => {
      mocks.editor = anEditor();
      mocks.hasExercicesChanges.mockReturnValue(true);
      const { user } = renderEditForm();
      await waitFor(() => expect(saveButton()).toBeEnabled());

      await user.click(
        screen.getByRole('button', { name: 'wiki.editform.cancel' }),
      );
      await user.click(
        await screen.findByRole('button', {
          name: 'wiki.page.edit.cancel.button.back',
        }),
      );

      expect(mocks.discardExercices).not.toHaveBeenCalled();
      expect(document.getElementById('pageForm')).toBeInTheDocument();
    });

    test('« Annuler » on an unchanged form leaves at once, discarding the session', async () => {
      const editor = anEditor();
      mocks.editor = editor;
      const { user } = renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });

      await user.click(
        screen.getByRole('button', { name: 'wiki.editform.cancel' }),
      );

      expect(mocks.discardExercices).toHaveBeenCalledWith(editor);
      expect(await screen.findByText('the saved page')).toBeInTheDocument();
    });

    test('without the editor of the extension, no session: nothing to save, commit or discard', async () => {
      mocks.hasExercicesChanges.mockReturnValue(true);
      const { user } = renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });

      expect(saveButton()).toBeDisabled();
      await act(() => commitPageExercices());
      await user.click(
        screen.getByRole('button', { name: 'wiki.editform.cancel' }),
      );

      expect(await screen.findByText('the saved page')).toBeInTheDocument();
      expect(mocks.hasExercicesChanges).not.toHaveBeenCalled();
      expect(mocks.commitExercices).not.toHaveBeenCalled();
      expect(mocks.discardExercices).not.toHaveBeenCalled();
    });

    test('a refused commit keeps the save waiting in the form, with « Réessayer »', async () => {
      const editor = anEditor();
      mocks.editor = editor;
      const { user } = renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      mocks.commitExercices.mockResolvedValueOnce({
        closed: false,
        refused: [
          {
            activityId: '3f0c2a8e-6b1d-4c1e-9a57-0b5c7f1d2e3a',
            action: 'published',
            errorKey: 'host.unavailable',
            retryable: true,
          },
        ],
        retryable: true,
      });

      // as the route action does once the page is saved
      let saved = false;
      act(() => {
        void commitPageExercices().then(() => (saved = true));
      });

      expect(
        await screen.findByText('wiki.exercices.commit.refused'),
      ).toBeInTheDocument();
      expect(mocks.commitExercices).toHaveBeenCalledWith(editor);
      expect(saved).toBe(false);

      mocks.commitExercices.mockResolvedValueOnce({
        closed: true,
        refused: [],
        retryable: false,
      });
      await user.click(
        screen.getByRole('button', { name: 'wiki.exercices.commit.retry' }),
      );

      await waitFor(() => expect(saved).toBe(true));
      expect(mocks.commitExercices).toHaveBeenCalledTimes(2);
      expect(mocks.commitExercices).toHaveBeenLastCalledWith(editor);
      expect(
        screen.queryByText('wiki.exercices.commit.refused'),
      ).not.toBeInTheDocument();
    });

    test('a failed commit offers « Réessayer », and going on leads to the saved page', async () => {
      mocks.editor = anEditor();
      vi.spyOn(console, 'error').mockImplementation(() => undefined);
      const { user } = renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      mocks.commitExercices.mockRejectedValueOnce(
        new TypeError('Failed to fetch'),
      );

      let saved = false;
      act(() => {
        void commitPageExercices().then(() => (saved = true));
      });

      expect(
        await screen.findByText('wiki.exercices.commit.failed'),
      ).toBeInTheDocument();
      expect(
        screen.getByRole('button', { name: 'wiki.exercices.commit.retry' }),
      ).toBeInTheDocument();

      await user.click(
        screen.getByRole('button', { name: 'wiki.exercices.commit.continue' }),
      );

      await waitFor(() => expect(saved).toBe(true));
      expect(mocks.commitExercices).toHaveBeenCalledTimes(1);
    });

    test('a conflict with the commit of someone else is told, without « Réessayer »', async () => {
      mocks.editor = anEditor();
      renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      mocks.commitExercices.mockResolvedValueOnce({
        closed: true,
        refused: [
          {
            activityId: '3f0c2a8e-6b1d-4c1e-9a57-0b5c7f1d2e3a',
            action: 'updated',
            errorKey: 'activity.version_conflict',
            retryable: false,
          },
        ],
        retryable: false,
      });

      act(() => {
        void commitPageExercices();
      });

      expect(
        await screen.findByText('wiki.exercices.commit.conflict'),
      ).toBeInTheDocument();
      expect(
        screen.queryByRole('button', { name: 'wiki.exercices.commit.retry' }),
      ).not.toBeInTheDocument();
      expect(
        screen.getByRole('button', { name: 'wiki.exercices.commit.continue' }),
      ).toBeInTheDocument();
    });

    test('refusals for good are explained once per meaning, without « Réessayer »', async () => {
      mocks.editor = anEditor();
      renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      const refused = (errorKey: string, activityId: string) => ({
        activityId,
        action: 'deleted',
        errorKey,
        retryable: false,
      });
      mocks.commitExercices.mockResolvedValueOnce({
        closed: false,
        refused: [
          refused('activity.hosted', '3f0c2a8e-6b1d-4c1e-9a57-0b5c7f1d2e3a'),
          refused('activity.hosted', '6a1f3c2d-0e4b-4f5a-8c7d-9b2e1f0a3c4d'),
          refused(
            'user.insufficient_rights',
            '7b2e4d3f-1a5c-4e6b-9d8f-0c3a2b1e4d5f',
          ),
          refused('activity.not_found', '8c3f5e4a-2b6d-4f7c-8e9a-1d4b3c2f5e6a'),
          refused(
            'activity.unexpected',
            '9d4a6f5b-3c7e-4a8d-9f0b-2e5c4d3a6f7b',
          ),
        ],
        retryable: false,
      });

      act(() => {
        void commitPageExercices();
      });

      expect(
        await screen.findByText('wiki.exercices.commit.refused'),
      ).toBeInTheDocument();
      expect(
        screen.getAllByRole('listitem').map((item) => item.textContent),
      ).toEqual([
        'wiki.exercices.commit.rejected.hosted',
        'wiki.exercices.commit.rejected.rights',
        'wiki.exercices.commit.rejected.notfound',
        'wiki.exercices.commit.rejected.other',
      ]);
      expect(
        screen.queryByText('wiki.exercices.commit.retry.hint'),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole('button', { name: 'wiki.exercices.commit.retry' }),
      ).not.toBeInTheDocument();
    });

    test('an editor destroyed before its commit is told, without « Réessayer »', async () => {
      mocks.editor = anEditor();
      vi.spyOn(console, 'error').mockImplementation(() => undefined);
      renderEditForm();
      await screen.findByRole('form', { name: 'exercise' });
      mocks.commitExercices.mockRejectedValueOnce(
        new ExercicesEditorDestroyedError(),
      );

      act(() => {
        void commitPageExercices();
      });

      expect(
        await screen.findByText('wiki.exercices.commit.lost'),
      ).toBeInTheDocument();
      expect(
        screen.queryByText('wiki.exercices.commit.failed'),
      ).not.toBeInTheDocument();
      expect(
        screen.queryByRole('button', { name: 'wiki.exercices.commit.retry' }),
      ).not.toBeInTheDocument();
    });
  });
});
