import { LoadingScreen, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import AIForm from '~/components/AI/AIForm/AIForm';
import AIFormSchoolType from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import { AIStepHeader } from '~/components/AI/AIStepHeader/AIStepHeader';
import { AIStepLayout } from '~/components/AI/AIStepLayout/AIStepLayout';
import { useAISequenceStep1 } from './useAISequenceStep1';
import AIFormLevel from '~/components/AI/AIForm/AIFormLevel/AIFormLevel';
import AIFormSubject from '~/components/AI/AIForm/AIFormSubject/AIFormSubject';
import AIFormNavigation from '~/components/AI/AIForm/AIFormNavigation/AIFormNavigation';
import AIFormJobFamily from '~/components/AI/AIForm/AIFormJobFamily/AIFormJobFamily';
import { useReferentiel } from '../../../useReferentiel';

export const AISequenceStep1 = () => {
  const {
    formValues,
    defaultValues,
    formMethods,
    handleSchoolTypeChange,
    handleLevelChange,
    handleJobFamilyChange,
    handleSubjectChange,
    onSubmit,
    handleBackButtonClick,
  } = useAISequenceStep1();

  const {
    schoolTypeValues,
    levelValues,
    jobFamilies,
    subjectValues,
    specificSubjectValues,
    isLoading,
  } = useReferentiel(formValues);

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  if (isLoading) {
    return <LoadingScreen />;
  }

  return (
    <AIStepLayout>
      <AIStepHeader
        title={t('wiki.assistant.ai.step1.title')}
        description={t('wiki.assistant.ai.step1.description')}
        currentStep={1}
        nbSteps={5}
      />
      {/* AI Sequence Step 1 Form */}
      <AIForm
        id="aiSequenceStep1Form"
        defaultValues={defaultValues}
        formMethods={formMethods}
        onSubmit={onSubmit}
      >
        {/* Choose School Type */}
        <AIFormSchoolType
          data={schoolTypeValues}
          onChange={handleSchoolTypeChange}
        />

        {/* Choose Level */}
        {formValues.schoolType && (
          <AIFormLevel data={levelValues} onChange={handleLevelChange} />
        )}

        {/* Choose Job Family (lycee pro & agricole) */}
        {formValues.level && jobFamilies && (
          <AIFormJobFamily
            data={jobFamilies}
            onChange={handleJobFamilyChange}
          />
        )}

        {/* Choose Subject */}
        {jobFamilies && formValues.jobFamily && (
          <AIFormSubject
            subjects={subjectValues}
            specificSubjects={specificSubjectValues}
            onChange={handleSubjectChange}
          />
        )}
        {!jobFamilies && formValues.level && (
          <AIFormSubject
            subjects={subjectValues}
            specificSubjects={specificSubjectValues}
            onChange={handleSubjectChange}
          />
        )}

        {/* Previous and Next buttons */}
        <AIFormNavigation handleBackButtonClick={handleBackButtonClick} />
      </AIForm>
    </AIStepLayout>
  );
};
