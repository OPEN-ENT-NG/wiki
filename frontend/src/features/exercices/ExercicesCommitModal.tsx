import { ERROR_KEYS } from '@edifice.io/exercices-frontend/lib';
import { Button, Modal, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import {
  continueAfterCommit,
  retryPageExercices,
  useCommitOutcome,
  useCommitRetrying,
} from './editSession';

/** Meaning of an exercise refused for good, as an i18n key; a generic one for any other. */
const REJECTION_KEYS: Record<string, string> = {
  [ERROR_KEYS.ACTIVITY_HOSTED]: 'wiki.exercices.commit.rejected.hosted',
  [ERROR_KEYS.INSUFFICIENT_RIGHTS]: 'wiki.exercices.commit.rejected.rights',
  [ERROR_KEYS.ACTIVITY_NOT_FOUND]: 'wiki.exercices.commit.rejected.notfound',
};
const OTHER_REJECTION = 'wiki.exercices.commit.rejected.other';

/**
 * Shown when the page is saved but its exercises are not all committed: the save waits
 * here, the editor still open. « Réessayer » commits what is left, offered only when the
 * library says a retry may succeed (`retryable`); refusals for good are explained, once per
 * meaning. Going on (or closing) leads to the saved page.
 */
export const ExercicesCommitModal = () => {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);
  const outcome = useCommitOutcome();
  const retrying = useCommitRetrying();

  if (!outcome) return null;

  const rejections = [
    ...new Set(
      outcome.rejected.map(
        ({ errorKey }) => REJECTION_KEYS[errorKey] ?? OTHER_REJECTION,
      ),
    ),
  ];

  return (
    <Modal
      id="exercices-commit-modal"
      isOpen
      onModalClose={continueAfterCommit}
      size="md"
      focusId=""
    >
      <Modal.Header onModalClose={continueAfterCommit}>
        {t('wiki.exercices.commit.title')}
      </Modal.Header>
      <Modal.Body>
        {outcome.failed && <p>{t('wiki.exercices.commit.failed')}</p>}
        {outcome.lost && <p>{t('wiki.exercices.commit.lost')}</p>}
        {(outcome.pending.length > 0 || rejections.length > 0) && (
          <p>{t('wiki.exercices.commit.refused')}</p>
        )}
        {rejections.length > 0 && (
          <ul>
            {rejections.map((key) => (
              <li key={key}>{t(key)}</li>
            ))}
          </ul>
        )}
        {outcome.conflicts.length > 0 && (
          <p>{t('wiki.exercices.commit.conflict')}</p>
        )}
        {outcome.retryable && <p>{t('wiki.exercices.commit.retry.hint')}</p>}
      </Modal.Body>
      <Modal.Footer>
        <Button
          type="button"
          color="tertiary"
          variant="ghost"
          onClick={continueAfterCommit}
          disabled={retrying}
        >
          {t('wiki.exercices.commit.continue')}
        </Button>
        {outcome.retryable && (
          <Button
            type="button"
            color="primary"
            variant="filled"
            isLoading={retrying}
            disabled={retrying}
            onClick={() => void retryPageExercices()}
          >
            {t('wiki.exercices.commit.retry')}
          </Button>
        )}
      </Modal.Footer>
    </Modal>
  );
};
