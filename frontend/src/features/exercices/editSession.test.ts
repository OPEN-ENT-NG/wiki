import {
  type CommitReport,
  ExercicesEditorDestroyedError,
  type RefusedExercice,
} from '@edifice.io/exercices-frontend/lib';
import { act, renderHook } from '@testing-library/react';
import {
  commitPageExercices,
  continueAfterCommit,
  type ExercicesEditor,
  registerPageEditor,
  retryPageExercices,
  useCommitOutcome,
} from './editSession';

const mocks = vi.hoisted(() => ({
  commitExercices: vi.fn(),
}));

vi.mock('@edifice.io/exercices-frontend/lib', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  commitExercices: mocks.commitExercices,
}));

const VERSION_CONFLICT = 'activity.version_conflict';

const ACTIVITY_A = '3f0c2a8e-6b1d-4c1e-9a57-0b5c7f1d2e3a';
const ACTIVITY_B = '6a1f3c2d-0e4b-4f5a-8c7d-9b2e1f0a3c4d';

/** A page editor: the functions under test only hand it over to the library. */
const anEditor = () => ({}) as ExercicesEditor;

/** A refusal as the library reports it. */
const refusal = (
  activityId: string,
  action: RefusedExercice['action'],
  errorKey: string,
  retryable = false,
): RefusedExercice => ({ activityId, action, errorKey, retryable });

/** A commit report, retryable when one of its refusals is. */
const report = (refused: RefusedExercice[], closed = false): CommitReport => ({
  closed,
  refused,
  retryable: refused.some((each) => each.retryable),
});

/** Whether `promise` has settled, once pending callbacks have run. */
async function isSettled(promise: Promise<unknown>) {
  let settled = false;
  void promise.then(() => (settled = true));
  await act(async () => {
    await new Promise((resolve) => setTimeout(resolve, 0));
  });
  return settled;
}

describe('edit session of the exercises of a page', () => {
  let unregister: () => void = () => undefined;

  afterEach(() => {
    act(() => continueAfterCommit());
    unregister();
    unregister = () => undefined;
    vi.clearAllMocks();
    vi.restoreAllMocks();
  });

  test('commits nothing without the editor of a page form', async () => {
    await commitPageExercices();

    expect(mocks.commitExercices).not.toHaveBeenCalled();
  });

  test('commits the session of the registered editor, and goes on when everything is committed', async () => {
    const editor = anEditor();
    unregister = registerPageEditor(editor);
    mocks.commitExercices.mockResolvedValue(report([], true));

    await commitPageExercices();

    expect(mocks.commitExercices).toHaveBeenCalledWith(editor);
  });

  test('keeps the save waiting on refused exercises, until a retry commits them', async () => {
    const editor = anEditor();
    unregister = registerPageEditor(editor);
    const { result } = renderHook(() => useCommitOutcome());
    const unavailable = refusal(
      ACTIVITY_A,
      'published',
      'host.unavailable',
      true,
    );
    mocks.commitExercices.mockResolvedValueOnce(report([unavailable]));

    const save = commitPageExercices();

    expect(await isSettled(save)).toBe(false);
    expect(result.current).toEqual({
      failed: false,
      lost: false,
      pending: [unavailable],
      rejected: [],
      conflicts: [],
      retryable: true,
    });

    mocks.commitExercices.mockResolvedValueOnce(report([], true));
    await act(() => retryPageExercices());

    expect(mocks.commitExercices).toHaveBeenCalledTimes(2);
    expect(mocks.commitExercices).toHaveBeenLastCalledWith(editor);
    expect(await isSettled(save)).toBe(true);
    expect(result.current).toBeNull();
  });

  test('keeps the save waiting on a commit that failed, and retries it', async () => {
    const editor = anEditor();
    unregister = registerPageEditor(editor);
    const { result } = renderHook(() => useCommitOutcome());
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    // the service did not answer, then the session was busy (409 edit_session.busy)
    mocks.commitExercices
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockRejectedValueOnce(new Error('edit_session.busy'));

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);
    expect(result.current).toMatchObject({ failed: true, retryable: true });

    await act(() => retryPageExercices());
    expect(await isSettled(save)).toBe(false);
    expect(result.current).toMatchObject({ failed: true, retryable: true });

    mocks.commitExercices.mockResolvedValueOnce(report([], true));
    await act(() => retryPageExercices());

    expect(mocks.commitExercices).toHaveBeenCalledTimes(3);
    expect(await isSettled(save)).toBe(true);
  });

  test('offers no retry for an exercise changed meanwhile by someone else', async () => {
    unregister = registerPageEditor(anEditor());
    const { result } = renderHook(() => useCommitOutcome());
    mocks.commitExercices.mockResolvedValueOnce(
      report([refusal(ACTIVITY_A, 'updated', VERSION_CONFLICT)], true),
    );

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);
    expect(result.current).toMatchObject({
      failed: false,
      pending: [],
      rejected: [],
      conflicts: [{ activityId: ACTIVITY_A, errorKey: VERSION_CONFLICT }],
      retryable: false,
    });

    await act(() => retryPageExercices());
    expect(mocks.commitExercices).toHaveBeenCalledTimes(1);

    act(() => continueAfterCommit());
    expect(await isSettled(save)).toBe(true);
    expect(result.current).toBeNull();
  });

  test('retries what is left beside a conflict', async () => {
    unregister = registerPageEditor(anEditor());
    const { result } = renderHook(() => useCommitOutcome());
    mocks.commitExercices.mockResolvedValueOnce(
      report([
        refusal(ACTIVITY_A, 'updated', VERSION_CONFLICT),
        refusal(ACTIVITY_B, 'deleted', 'edit_session.commit_failed', true),
      ]),
    );

    void commitPageExercices();
    await isSettled(Promise.resolve());

    expect(result.current).toMatchObject({
      pending: [{ activityId: ACTIVITY_B }],
      rejected: [],
      conflicts: [{ activityId: ACTIVITY_A }],
      retryable: true,
    });
  });

  test('offers no retry when only refusals for good are left, and keeps their key', async () => {
    unregister = registerPageEditor(anEditor());
    const { result } = renderHook(() => useCommitOutcome());
    const hosted = refusal(ACTIVITY_A, 'deleted', 'activity.hosted');
    const rights = refusal(ACTIVITY_B, 'published', 'user.insufficient_rights');
    mocks.commitExercices.mockResolvedValueOnce(report([hosted, rights]));

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);
    expect(result.current).toEqual({
      failed: false,
      lost: false,
      pending: [],
      rejected: [hosted, rights],
      conflicts: [],
      retryable: false,
    });

    await act(() => retryPageExercices());
    expect(mocks.commitExercices).toHaveBeenCalledTimes(1);
  });

  test('tells that the exercises are lost when the editor was destroyed first, without retry', async () => {
    unregister = registerPageEditor(anEditor());
    const { result } = renderHook(() => useCommitOutcome());
    const error = vi
      .spyOn(console, 'error')
      .mockImplementation(() => undefined);
    mocks.commitExercices.mockRejectedValueOnce(
      new ExercicesEditorDestroyedError(),
    );

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);
    expect(result.current).toMatchObject({
      failed: false,
      lost: true,
      retryable: false,
    });
    expect(error).toHaveBeenCalledWith(
      '[wiki] exercises of the page lost with its editor:',
      expect.any(ExercicesEditorDestroyedError),
    );

    await act(() => retryPageExercices());
    expect(mocks.commitExercices).toHaveBeenCalledTimes(1);

    act(() => continueAfterCommit());
    expect(await isSettled(save)).toBe(true);
  });

  test('lets the user go on to the saved page without committing what is left', async () => {
    unregister = registerPageEditor(anEditor());
    mocks.commitExercices.mockResolvedValue(
      report([refusal(ACTIVITY_A, 'published', 'host.unavailable', true)]),
    );

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);

    act(() => continueAfterCommit());

    expect(await isSettled(save)).toBe(true);
    expect(mocks.commitExercices).toHaveBeenCalledTimes(1);
  });

  test('ends the wait of the save when the page form goes away', async () => {
    unregister = registerPageEditor(anEditor());
    mocks.commitExercices.mockRejectedValue(new Error('offline'));
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    const save = commitPageExercices();
    expect(await isSettled(save)).toBe(false);

    act(() => unregister());

    expect(await isSettled(save)).toBe(true);
  });
});
