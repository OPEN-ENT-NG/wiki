import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { AIChooseTypePreview } from '~/components/AI/AIChooseTypePreview/AIChooseTypePreview';

export const AISequencePreview = () => {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <>
      <AIChooseTypePreview
        title={t(
          'wiki.assistant.ai.render.sequence.preview.sujet',
          'Sujet traité',
        )}
      />
      <AIChooseTypePreview
        title={t(
          'wiki.assistant.ai.render.sequence.preview.interest',
          'Intérêt pédagogique',
        )}
      />
      <AIChooseTypePreview
        title={t(
          'wiki.assistant.ai.render.sequence.preview.skills',
          'Compétences à acquérir',
        )}
      />
      <AIChooseTypePreview
        title={t('wiki.assistant.ai.render.sequence.preview.amorce', 'Amorce')}
      />
      <AIChooseTypePreview
        title={t(
          'wiki.assistant.ai.render.sequence.preview.activities',
          'Activités',
        )}
      />
    </>
  );
};
