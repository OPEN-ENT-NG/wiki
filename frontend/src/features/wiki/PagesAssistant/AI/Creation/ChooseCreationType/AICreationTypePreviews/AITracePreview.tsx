import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { AIChooseTypePreview } from '~/components/AI/AIChooseTypePreview/AIChooseTypePreview';

export const AITracePreview = () => {
  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <>
      <AIChooseTypePreview
        title={t('wiki.assistant.ai.render.trace.chapter1', 'Chapitre 1')}
      />
      <AIChooseTypePreview
        title={t('wiki.assistant.ai.render.trace.chapter2', 'Chapitre 2')}
      />
      <AIChooseTypePreview
        title={t('wiki.assistant.ai.render.trace.chapter3', 'Chapitre 3')}
      />
    </>
  );
};
