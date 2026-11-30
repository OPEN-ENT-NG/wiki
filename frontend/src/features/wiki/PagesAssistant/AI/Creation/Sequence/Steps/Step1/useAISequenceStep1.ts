import { useNavigate, useParams } from 'react-router-dom';
import {
  usePagesAssistantActions,
  useSequenceFormValuesStore,
} from '~/store/assistant/sequence/sequenceStore';
import {
  AIFormSchoolTypeValues,
  SchoolTypeValue,
} from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import { ChangeEvent } from 'react';
import { AIFormLevelValues } from '~/components/AI/AIForm/AIFormLevel/AIFormLevel';
import { AIFormJobFamily } from '~/components/AI/AIForm/AIFormJobFamily/AIFormJobFamily';
import { AIFormSubjectValues } from '~/components/AI/AIForm/AIFormSubject/AIFormSubject';

export type AISequenceStep1FormValues = AIFormSchoolTypeValues &
  AIFormLevelValues &
  AIFormJobFamily &
  AIFormSubjectValues;

export const useAISequenceStep1 = () => {
  // get the Form Values from the Store
  const formValues = useSequenceFormValuesStore();
  const { setFormValues } = usePagesAssistantActions();

  const navigate = useNavigate();
  const params = useParams();

  // form defaultValues (from the FormValues store or initialized)
  const defaultValues: AISequenceStep1FormValues = {
    schoolType: formValues.schoolType,
    level: formValues.level,
    jobFamily: formValues.jobFamily,
    subject: formValues.subject,
  };

  // Form onChange Handlers
  // -----------------------------------------
  // SchoolType
  const handleSchoolTypeChange = (schoolType: SchoolTypeValue) => {
    setFormValues({
      ...formValues,
      schoolType,
    });
  };
  // Level
  const handleLevelChange = (event: ChangeEvent<HTMLInputElement>) => {
    setFormValues({
      ...formValues,
      level: event.target.value,
    });
  };
  // Job Family
  const handleJobFamilyChange = (jobFamily: string) => {
    setFormValues({
      ...formValues,
      jobFamily,
    });
  };
  // Subject
  const handleSubjectChange = (event: ChangeEvent<HTMLInputElement>) => {
    setFormValues({
      ...formValues,
      subject: event.target.value,
    });
  };

  // submit function called by react hook form
  // - add form values to FormValues Store
  // - navigate to step 2
  const onSubmit = async (step1FormValues: AISequenceStep1FormValues) => {
    console.log('step1FormValues', step1FormValues);
    setFormValues({ ...formValues, ...step1FormValues });
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/sequence/step2`);
  };

  const handlePreviousClick = () => {
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/choose`);
  };

  return {
    defaultValues,
    formValues,
    handleSchoolTypeChange,
    handleLevelChange,
    handleJobFamilyChange,
    handleSubjectChange,
    handlePreviousClick,
    onSubmit,
  };
};
