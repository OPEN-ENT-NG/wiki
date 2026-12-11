import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { useAITraceStep2 } from './useAITraceStep2';
import { AIStepLayout } from '~/components/AI/AIStepLayout/AIStepLayout';
import { AIStepHeader } from '~/components/AI/AIStepHeader/AIStepHeader';
import AIForm from '~/components/AI/AIForm/AIForm';
import AIFormSequenceField from '~/components/AI/AIForm/AIFormSequenceField/AIFormSequenceField';
import AIFormNavigation from '~/components/AI/AIForm/AIFormNavigation/AIFormNavigation';
import { useReferentiel } from '../../../useReferentiel';
import AIFormKeywords from '~/components/AI/AIForm/AIFormKeywords/AIFormKeywords';

export const AITraceStep2 = () => {
  const {
    defaultValues,
    formValues,
    handleSequenceTypeChange,
    handleSequenceProgramChange,
    handleSequenceThemeChange,
    handleKeywordsChange,
    handleBackButtonClick,
    onSubmit,
  } = useAITraceStep2();

  const { sequenceValues } = useReferentiel(formValues);

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  if (!sequenceValues) return;

  return (
    <AIStepLayout>
      <AIStepHeader
        title={t('wiki.assistant.ai.step2.title')}
        description={t('wiki.assistant.ai.step2.description')}
        currentStep={2}
        nbSteps={5}
      />
      <AIForm
        id="aiSequenceStep2Form"
        defaultValues={defaultValues}
        onSubmit={onSubmit}
      >
        {/* Choose Sequence */}
        <AIFormSequenceField
          data={sequenceValues}
          sequenceType={formValues.sequenceType}
          positionNumber={1}
          withSeances={false}
          onChangeSequenceType={handleSequenceTypeChange}
          onChangeSequenceProgram={handleSequenceProgramChange}
          onChangeSequenceTheme={handleSequenceThemeChange}
        />

        {/* Input keywords */}
        <AIFormKeywords positionNumber={2} onChange={handleKeywordsChange} />

        {/* Previous and Next buttons */}
        <AIFormNavigation
          isFinalStep={true}
          handleBackButtonClick={handleBackButtonClick}
        />
      </AIForm>
    </AIStepLayout>
  );
};
