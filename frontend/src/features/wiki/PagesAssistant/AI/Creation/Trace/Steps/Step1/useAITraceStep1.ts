import { useNavigate, useParams } from 'react-router-dom';
import {
  usePagesAssistantActions,
  useTraceFormValuesStore,
} from '~/store/assistant/trace/traceStore';
import { AIFormLevelValues } from '~/components/AI/AIForm/AIFormLevel/AIFormLevel';
import { AIFormSubjectValues } from '~/components/AI/AIForm/AIFormSubject/AIFormSubject';
import {
  AIFormSchoolTypeValues,
  SchoolTypeValue,
} from '~/components/AI/AIForm/AIFormSchoolType/AIFormSchoolType';
import AIFormJobFamily from '~/components/AI/AIForm/AIFormJobFamily/AIFormJobFamily';
import { ChangeEvent } from 'react';

export type AITraceStep1FormValues = AIFormSchoolTypeValues &
  AIFormLevelValues &
  AIFormJobFamily &
  AIFormSubjectValues;

export const useAITraceStep1 = () => {
  const formValues = useTraceFormValuesStore();
  const { setFormValues } = usePagesAssistantActions();

  const navigate = useNavigate();
  const params = useParams();

  // form defaultValues (from the FormValues store or initialized)
  const defaultValues: AITraceStep1FormValues = {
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
  const onSubmit = async (step1FormValues: AITraceStep1FormValues) => {
    // Add values to store
    setFormValues({ ...formValues, ...step1FormValues });
    // Navigate to next step
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/trace/step2`);
  };

  const handleBackButtonClick = () => {
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/choose`);
  };

  return {
    defaultValues,
    formValues,
    handleSchoolTypeChange,
    handleLevelChange,
    handleJobFamilyChange,
    handleSubjectChange,
    handleBackButtonClick,
    onSubmit,
  };
};
