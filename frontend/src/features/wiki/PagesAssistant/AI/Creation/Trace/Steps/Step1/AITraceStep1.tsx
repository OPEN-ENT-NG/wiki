import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { useAITraceStep1 } from './useAITraceStep1';
import { AIStepLayout } from '~/components/AI/AIStepLayout/AIStepLayout';
import { AIStepHeader } from '~/components/AI/AIStepHeader/AIStepHeader';
import AIForm from '~/components/AI/AIForm/AIForm';
import AIFormSchoolType from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import AIFormLevel from '~/components/AI/AIForm/AIFormLevel/AIFormLevel';
import AIFormJobFamily from '~/components/AI/AIForm/AIFormJobFamily/AIFormJobFamily';
import AIFormSubject from '~/components/AI/AIForm/AIFormSubject/AIFormSubject';
import AIFormNavigation from '~/components/AI/AIForm/AIFormNavigation/AIFormNavigation';
import { useReferentiel } from '../../../useReferentiel';

export const AITraceStep1 = () => {
  const {
    formValues,
    defaultValues,
    handleSchoolTypeChange,
    handleLevelChange,
    handleJobFamilyChange,
    handleSubjectChange,
    onSubmit,
    handleBackButtonClick,
  } = useAITraceStep1();

  const { schoolTypeValues, levelValues, jobFamilies, subjectValues } =
    useReferentiel(formValues);

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  return (
    <AIStepLayout>
      <AIStepHeader
        title={t('wiki.assistant.ai.step1.title')}
        description={t('wiki.assistant.ai.step1.description')}
        currentStep={1}
        nbSteps={3}
      />
      {/* AI Trace Step 1 Form */}
      <AIForm
        id="aiTraceStep1Form"
        defaultValues={defaultValues}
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

        {/* If Lycee pro, choose Profession */}
        {formValues.level && formValues.schoolType === 'lycee_pro' && (
          <AIFormJobFamily
            data={jobFamilies}
            onChange={handleJobFamilyChange}
          />
        )}

        {/* Choose Subject */}
        {formValues.schoolType === 'lycee_pro' && formValues.jobFamily && (
          <AIFormSubject data={subjectValues} onChange={handleSubjectChange} />
        )}
        {formValues.schoolType !== 'lycee_pro' && formValues.level && (
          <AIFormSubject data={subjectValues} onChange={handleSubjectChange} />
        )}

        {/* Previous and Next buttons */}
        <AIFormNavigation handleBackButtonClick={handleBackButtonClick} />
      </AIForm>
    </AIStepLayout>
  );
};
