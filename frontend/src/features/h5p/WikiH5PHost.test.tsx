import { render, screen } from '@testing-library/react';
import { ReactNode } from 'react';
import { getWikiHostContext, WikiH5PHost } from './WikiH5PHost';

const mocks = vi.hoisted(() => ({
  H5PHostProvider: vi.fn(),
}));

vi.mock('@edifice.io/h5p-frontend/lib', () => ({
  H5PHostProvider: ({
    context,
    children,
  }: {
    context: unknown;
    children: ReactNode;
  }) => {
    mocks.H5PHostProvider(context);
    return <div data-testid="h5p-host">{children}</div>;
  },
}));

describe('getWikiHostContext', () => {
  test('targets the page of the wiki once the page exists', () => {
    expect(getWikiHostContext('wiki-1', 'page-1')).toEqual({
      app: 'wiki',
      resource: 'wiki-1',
      sub: 'page-1',
    });
  });

  test('has no sub while the page is being created', () => {
    const context = getWikiHostContext('wiki-1');

    expect(context).toEqual({ app: 'wiki', resource: 'wiki-1' });
    expect('sub' in context).toBe(false);
  });
});

describe('WikiH5PHost', () => {
  afterEach(() => {
    vi.clearAllMocks();
  });

  test('provides the page context to the H5P blocks below', () => {
    render(
      <WikiH5PHost wikiId="wiki-1" pageId="page-1">
        <span>editor</span>
      </WikiH5PHost>,
    );

    expect(screen.getByTestId('h5p-host')).toHaveTextContent('editor');
    expect(mocks.H5PHostProvider).toHaveBeenLastCalledWith({
      app: 'wiki',
      resource: 'wiki-1',
      sub: 'page-1',
    });
  });

  test('provides the wiki context alone for a new page', () => {
    render(
      <WikiH5PHost wikiId="wiki-1">
        <span>editor</span>
      </WikiH5PHost>,
    );

    expect(mocks.H5PHostProvider).toHaveBeenLastCalledWith({
      app: 'wiki',
      resource: 'wiki-1',
    });
  });

  test('keeps the same context object across renders of the same page', () => {
    const { rerender } = render(
      <WikiH5PHost wikiId="wiki-1" pageId="page-1">
        <span>editor</span>
      </WikiH5PHost>,
    );
    rerender(
      <WikiH5PHost wikiId="wiki-1" pageId="page-1">
        <span>editor</span>
      </WikiH5PHost>,
    );

    const [first, second] = mocks.H5PHostProvider.mock.calls.map(
      ([context]) => context,
    );
    expect(second).toBe(first);
  });
});
