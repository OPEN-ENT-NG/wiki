import { QueryClient } from '@tanstack/react-query';
import type { ActionFunctionArgs } from 'react-router-dom';
import {
  continueAfterCommit,
  type ExercicesEditor,
  registerPageEditor,
} from '~/features/exercices/editSession';
import { Page } from '~/models';
import { pageQueryOptions, wikiQueryOptions, wikiService } from '~/services';
import { action as createAction } from './create';
import { pageEditAction } from './pageEditAction';

const mocks = vi.hoisted(() => ({
  commitExercices: vi.fn(),
}));

vi.mock('@edifice.io/exercices-frontend/lib', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  commitExercices: mocks.commitExercices,
}));

const WIKI_ID = 'wiki-save-1';
const PAGE_ID = 'page-save-1';

/** The route action of a page form, posted with the fields of the form. */
const post = (
  action: (args: ActionFunctionArgs) => Promise<unknown>,
  path: string,
  params: Record<string, string>,
) => {
  const body = new FormData();
  body.append('title', 'A page with an exercise');
  body.append('content', '<p>An exercise</p>');
  body.append('isHidden', 'false');
  return action({
    params,
    request: new Request(`http://localhost${path}`, { method: 'POST', body }),
    context: {},
  }) as Promise<Response | null>;
};

describe('actions saving a page', () => {
  let queryClient: QueryClient;
  let unregister: () => void;
  const editor = {} as ExercicesEditor;

  beforeEach(() => {
    queryClient = new QueryClient();
    queryClient.setQueryData(wikiQueryOptions.findOne(WIKI_ID).queryKey, {
      _id: WIKI_ID,
      title: 'Wiki',
      pages: [{ _id: PAGE_ID, title: 'Page', isVisible: true }],
    } as never);
    vi.spyOn(wikiService, 'getWikiPages').mockResolvedValue([
      { _id: PAGE_ID, position: 1 },
    ] as Page[]);
    mocks.commitExercices.mockResolvedValue({
      closed: true,
      refused: [],
      retryable: false,
    });
    unregister = registerPageEditor(editor);
  });

  afterEach(() => {
    continueAfterCommit();
    unregister();
    vi.clearAllMocks();
    vi.restoreAllMocks();
  });

  describe('edition', () => {
    const save = () =>
      post(pageEditAction(queryClient), `/id/${WIKI_ID}/page/${PAGE_ID}/edit`, {
        wikiId: WIKI_ID,
        pageId: PAGE_ID,
      });

    test('commits the exercises of the form once the page is saved, then redirects', async () => {
      const updatePage = vi
        .spyOn(wikiService, 'updatePage')
        .mockResolvedValue({ _id: PAGE_ID } as Page);

      const response = await save();

      expect(mocks.commitExercices).toHaveBeenCalledWith(editor);
      expect(updatePage.mock.invocationCallOrder[0]).toBeLessThan(
        mocks.commitExercices.mock.invocationCallOrder[0],
      );
      expect(response?.status).toBe(302);
      expect(response?.headers.get('Location')).toBe(
        `/id/${WIKI_ID}/page/${PAGE_ID}`,
      );
    });

    test('commits nothing when the page is not saved', async () => {
      vi.spyOn(wikiService, 'updatePage').mockResolvedValue({
        error: 'not saved',
      } as never);

      expect(await save()).toBeNull();

      expect(mocks.commitExercices).not.toHaveBeenCalled();
    });

    test('redirects only once the user has read what the commit left', async () => {
      vi.spyOn(wikiService, 'updatePage').mockResolvedValue({
        _id: PAGE_ID,
      } as Page);
      mocks.commitExercices.mockResolvedValue({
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
      let response: Response | null | undefined;

      void save().then((result) => (response = result));
      await vi.waitFor(() => expect(mocks.commitExercices).toHaveBeenCalled());
      await new Promise((resolve) => setTimeout(resolve, 0));
      expect(response).toBeUndefined();

      continueAfterCommit();

      await vi.waitFor(() => expect(response?.status).toBe(302));
    });

    test('saves the page alone without the editor of a page form', async () => {
      unregister();
      vi.spyOn(wikiService, 'updatePage').mockResolvedValue({
        _id: PAGE_ID,
      } as Page);

      const response = await save();

      expect(mocks.commitExercices).not.toHaveBeenCalled();
      expect(response?.status).toBe(302);
    });
  });

  describe('creation', () => {
    const save = () =>
      post(createAction(queryClient), `/id/${WIKI_ID}/page/create`, {
        wikiId: WIKI_ID,
      });

    beforeEach(() => {
      queryClient.setQueryData(
        pageQueryOptions.findAllFromWiki({ wikiId: WIKI_ID, content: false })
          .queryKey,
        [{ _id: PAGE_ID, position: 1 }] as Page[],
      );
    });

    test('commits the exercises of the form once the page is created, then redirects', async () => {
      const createPage = vi
        .spyOn(wikiService, 'createPage')
        .mockResolvedValue({ _id: 'page-new' } as Page);

      const response = await save();

      expect(mocks.commitExercices).toHaveBeenCalledWith(editor);
      expect(createPage.mock.invocationCallOrder[0]).toBeLessThan(
        mocks.commitExercices.mock.invocationCallOrder[0],
      );
      expect(response?.headers.get('Location')).toBe(
        `/id/${WIKI_ID}/page/page-new`,
      );
    });

    test('commits nothing when the page is not created', async () => {
      vi.spyOn(wikiService, 'createPage').mockResolvedValue({
        error: 'not created',
      } as never);

      expect(await save()).toBeNull();

      expect(mocks.commitExercices).not.toHaveBeenCalled();
    });
  });
});
