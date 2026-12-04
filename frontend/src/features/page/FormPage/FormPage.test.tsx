import { createPortal } from 'react-dom';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { render, screen, within } from '~/mocks/setup';
import { queryClient } from '~/providers';
import { wikiQueryOptions } from '~/services';
import { FormPage } from './FormPage';

const WIKI_ID = 'wiki-form-1';

const mocks = vi.hoisted(() => ({
  editorProps: vi.fn(),
  submit: vi.fn(),
}));

/**
 * The page editor, with a modal of the Exercices extension open: the extension renders it
 * from the editor, in a portal, with its own form.
 */
vi.mock('@edifice.io/react/editor', () => ({
  Editor: (props: { extensions?: unknown[] }) => {
    mocks.editorProps(props);
    return createPortal(
      <form aria-label="exercise" onSubmit={(event) => event.preventDefault()}>
        <button type="submit">create the exercise</button>
      </form>,
      document.body,
    );
  },
}));

vi.mock('react-router-dom', async () => {
  const router =
    await vi.importActual<typeof import('react-router-dom')>(
      'react-router-dom',
    );
  return { ...router, useSubmit: () => mocks.submit };
});

const renderFormPage = () => {
  const router = createMemoryRouter(
    [{ path: '/id/:wikiId/page/create', element: <FormPage /> }],
    { initialEntries: [`/id/${WIKI_ID}/page/create`] },
  );
  return render(<RouterProvider router={router} />);
};

describe('FormPage', () => {
  beforeEach(() => {
    // As the loader of the id/:wikiId route does before the page renders.
    queryClient.setQueryData(wikiQueryOptions.findOne(WIKI_ID).queryKey, {
      _id: WIKI_ID,
      title: 'Wiki',
      rights: ['creator:owner-1', 'group:group-1:read'],
      pages: [],
    } as never);
  });

  afterEach(() => {
    queryClient.removeQueries({
      queryKey: wikiQueryOptions.findOne(WIKI_ID).queryKey,
    });
    vi.clearAllMocks();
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
    const pageForm = document.getElementById('pageForm')!;
    const save = within(pageForm)
      .getAllByRole('button')
      .find((button) => button.getAttribute('type') === 'submit')!;
    await user.click(save);
    expect(mocks.submit).toHaveBeenCalledTimes(1);
  });
});
