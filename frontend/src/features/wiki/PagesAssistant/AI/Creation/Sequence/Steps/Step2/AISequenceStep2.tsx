import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import AIForm from '~/components/AI/AIForm/AIForm';
import { AIStepHeader } from '~/components/AI/AIStepHeader/AIStepHeader';
import { AIStepLayout } from '~/components/AI/AIStepLayout/AIStepLayout';
import { useAISequenceStep2 } from './useAISequenceStep2';
import AIFormSequenceField from '~/components/AI/AIForm/AIFormSequenceField/AIFormSequenceField';
import AIFormNavigation from '~/components/AI/AIForm/AIFormNavigation/AIFormNavigation';
import AIFormObjectives from '~/components/AI/AIForm/AIFormObjectives/AIFormObjectives';
import AIFormOptionalFields from '~/components/AI/AIForm/AIFormOptionalFields/AIFormOptionalFields';
import { useReferentiel } from '../../../useReferentiel';

export const AISequenceStep2 = () => {
  const {
    defaultValues,
    formValues,
    objectives,
    handleSequenceTypeChange,
    handleSequenceProgramChange,
    handleSequenceThemeChange,
    handleSequenceSeanceCountChange,
    handleSequenceSeanceDurationChange,
    handleObjectivesChange,
    handlePriorKnowledgeChange,
    handleAccrocheChange,
    handleDifficultiesChange,
    handleInclusionChange,
    handleBackButtonClick,
    onSubmit,
  } = useAISequenceStep2();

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
          onChangeSequenceType={handleSequenceTypeChange}
          onChangeSequenceProgram={handleSequenceProgramChange}
          onChangeSequenceTheme={handleSequenceThemeChange}
          onChangeSeanceCount={handleSequenceSeanceCountChange}
          onChangeSeanceDuration={handleSequenceSeanceDurationChange}
        />

        {/* Choose Objective */}
        <AIFormObjectives
          data={objectives}
          positionNumber={2}
          onChangeObjectives={handleObjectivesChange}
        />

        {/* Facultatives fields */}
        <AIFormOptionalFields
          onChangePriorKnowledge={handlePriorKnowledgeChange}
          onChangeAccroche={handleAccrocheChange}
          onChangeDifficulties={handleDifficultiesChange}
          onChangeInclusion={handleInclusionChange}
        />

        {/* Previous and Next buttons */}
        <AIFormNavigation
          isFinalStep={true}
          handleBackButtonClick={handleBackButtonClick}
        />
      </AIForm>
    </AIStepLayout>
  );
};
