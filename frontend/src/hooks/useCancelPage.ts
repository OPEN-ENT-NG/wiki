import {
  useBeforeUnload,
  useBlocker,
  useNavigate,
  useParams,
} from 'react-router-dom';
import { Page } from '~/models';

/**
 * Leaving the page form without saving: « Annuler », and the confirmation asked by the
 * navigation blocker when the form is dirty.
 *
 * `onDiscard` is called when the form is left without saving: by « Annuler » when nothing
 * blocks the navigation, or once the exit is confirmed (`handleConfirmLeave`). Closing the
 * confirmation (`handleClosePage`) goes back to the form: nothing is discarded.
 */
export const useCancelPage = (
  isDirty: boolean,
  page?: Page,
  onDiscard?: () => void,
) => {
  const params = useParams();

  const navigate = useNavigate();

  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      isDirty && currentLocation.pathname !== nextLocation.pathname,
  );

  const isBlocked = blocker.state === 'blocked';

  useBeforeUnload((event) => {
    if (isDirty) {
      event.preventDefault();
    }
  });

  const handleOnButtonCancel = () => {
    // a dirty form is left once the blocker's confirmation is accepted
    if (!isDirty) {
      onDiscard?.();
    }
    if (page) {
      navigate(`/id/${params.wikiId}/page/${page._id}`);
    } else {
      navigate(-1);
    }
  };

  const handleClosePage = () => {
    if (blocker.state === 'blocked') {
      blocker.reset();
    }
  };

  const handleConfirmLeave = () => {
    onDiscard?.();
    blocker.proceed?.();
  };

  return {
    handleOnButtonCancel,
    handleClosePage,
    handleConfirmLeave,
    isBlocked,
    blocker,
  };
};
