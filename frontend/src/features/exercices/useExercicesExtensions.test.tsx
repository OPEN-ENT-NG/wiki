import { Exercices } from '@edifice.io/exercices-frontend/lib';
import { renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import WikiAppProvider from '~/components/WikiApp/providers/WikiAppProvider';
import { wrapper } from '~/mocks/setup';
import {
  exercicePrintCard,
  useExercicesExtensions,
} from './useExercicesExtensions';

const WIKI_ID = 'wiki-exercices-1';
const ACTIVITY_ID = '3f0c2a8e-6b1d-4c1e-9a57-0b5c7f1d2e3a';

type PrintNodeView = (props: { node: { attrs: Record<string, unknown> } }) => {
  dom: HTMLElement;
};

/** DOM of the print node view for an `h5p` node holding `activityId`. */
const printed = (render: PrintNodeView, activityId: unknown) =>
  render({ node: { attrs: { activityId } } }).dom;

describe('exercicePrintCard', () => {
  const card = exercicePrintCard(
    'Exercice à faire en ligne',
    'https://ent.test',
    WIKI_ID,
  );

  test('prints the label and the link to the exercise in the printed wiki, kept on one page', () => {
    const dom = printed(card, ACTIVITY_ID.toUpperCase());

    expect(dom.querySelector('p')?.textContent).toBe(
      'Exercice à faire en ligne',
    );
    const link = dom.querySelector('a');
    expect(link?.getAttribute('href')).toBe(
      `https://ent.test/exercices/embed/${ACTIVITY_ID}?host=wiki:${WIKI_ID}`,
    );
    expect(link?.textContent).toBe(
      `https://ent.test/exercices/embed/${ACTIVITY_ID}?host=wiki:${WIKI_ID}`,
    );
    expect(link?.rel).toBe('noopener noreferrer');
    expect(dom.style.breakInside).toBe('avoid');
  });

  test('keeps the link on the embed page whatever the wiki id', () => {
    const dom = printed(
      exercicePrintCard('Exercice', 'https://ent.test', 'a&surface=x#y'),
      ACTIVITY_ID,
    );

    const href = new URL(dom.querySelector('a')!.href);
    expect(href.pathname).toBe(`/exercices/embed/${ACTIVITY_ID}`);
    expect([...href.searchParams]).toEqual([['host', 'wiki:a&surface=x#y']]);
    expect(href.hash).toBe('');
  });

  test.each([
    ['an id that is not a UUID', '../../wiki'],
    ['a script URL', 'javascript:alert(1)'],
    ['no id', undefined],
    ['a number', 42],
  ])('prints the label alone for %s', (_label, activityId) => {
    const dom = printed(card, activityId);

    expect(dom.querySelector('p')?.textContent).toBe(
      'Exercice à faire en ligne',
    );
    expect(dom.querySelector('a')).toBeNull();
  });
});

describe('useExercicesExtensions', () => {
  test('configures the Exercices node with the wiki, without shares', () => {
    const { result } = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper,
    });

    expect(result.current).toHaveLength(1);
    const [extension] = result.current;
    expect(extension.name).toBe('h5p');
    expect(extension.options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
    });
    // the wiki gives no shares: the Exercices service asks it for the rights
    expect(Reflect.get(extension.options, 'shares')).toBeUndefined();
    // the Wiki alone names no surface: its exercises count under the wiki
    expect(Reflect.get(extension.options, 'surface')).toBeUndefined();
  });

  test('passes the surface of an app embedding the Wiki to the Exercices node', () => {
    const embedded = ({ children }: { children: ReactNode }) =>
      wrapper({
        children: (
          <WikiAppProvider wikiId={WIKI_ID} exercicesSurface="communities">
            {children}
          </WikiAppProvider>
        ),
      });

    const { result } = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper: embedded,
    });

    expect(result.current[0].options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
      surface: 'communities',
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

  test('page mode keeps the block of the Exercices library', () => {
    const { result } = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper,
    });

    expect(result.current[0].config.addNodeView).toBe(
      Exercices.config.addNodeView,
    );
  });

  test('tells the listeners of the page form when its editor is created and destroyed', () => {
    const listeners = { onCreate: vi.fn(), onDestroy: vi.fn() };
    const { result } = renderHook(
      () => useExercicesExtensions(WIKI_ID, 'page', listeners),
      { wrapper },
    );
    const [extension] = result.current;
    const editor = { name: 'page editor' };
    const parent = vi.fn();

    // as TipTap calls the hooks of a node, with the hook of the extended node as parent
    Reflect.apply(extension.config.onCreate!, { editor, parent }, [{ editor }]);
    expect(parent).toHaveBeenCalledWith({ editor });
    expect(listeners.onCreate).toHaveBeenCalledWith(editor);
    expect(listeners.onDestroy).not.toHaveBeenCalled();

    Reflect.apply(extension.config.onDestroy!, { editor, parent }, [{}]);
    expect(parent).toHaveBeenCalledTimes(2);
    expect(listeners.onDestroy).toHaveBeenCalledWith(editor);
    // the node stays the Exercices node of the library
    expect(extension.name).toBe('h5p');
    expect(extension.config.addNodeView).toBe(Exercices.config.addNodeView);
  });

  test('keeps the Exercices node as is without listeners, and in print mode', () => {
    const listeners = { onCreate: vi.fn(), onDestroy: vi.fn() };
    const page = renderHook(() => useExercicesExtensions(WIKI_ID), {
      wrapper,
    });
    const print = renderHook(
      () => useExercicesExtensions(WIKI_ID, 'print', listeners),
      { wrapper },
    );

    expect(page.result.current[0].config.onCreate).toBe(
      Exercices.config.onCreate,
    );
    expect(print.result.current[0].config.onCreate).toBe(
      Exercices.config.onCreate,
    );
  });

  test('print mode keeps the h5p node and prints each exercise as a card with its link', () => {
    const { result } = renderHook(
      () => useExercicesExtensions(WIKI_ID, 'print'),
      { wrapper },
    );

    expect(result.current).toHaveLength(1);
    const [extension] = result.current;
    // the node stays in the schema, or TipTap drops the whole page content
    expect(extension.name).toBe('h5p');
    expect(extension.options).toMatchObject({
      application: 'wiki',
      resourceId: WIKI_ID,
    });
    const addNodeView = extension.config.addNodeView;
    expect(addNodeView).toBeDefined();
    expect(addNodeView).not.toBe(Exercices.config.addNodeView);
    const render = Reflect.apply(addNodeView!, {}, []) as PrintNodeView;
    const dom = printed(render, ACTIVITY_ID);
    expect(dom.querySelector('p')?.textContent).not.toBe('');
    expect(dom.querySelector('a')?.getAttribute('href')).toBe(
      `${window.location.origin}/exercices/embed/${ACTIVITY_ID}?host=wiki:${WIKI_ID}`,
    );
  });
});
