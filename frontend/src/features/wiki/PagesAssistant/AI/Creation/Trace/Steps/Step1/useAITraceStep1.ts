import { useNavigate, useParams } from 'react-router-dom';
import {
  DEFAULT_AI_FORM_VALUES,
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
import { useAIForm } from '~/components/AI/AIForm/useAIForm';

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

  // form instance created here (and passed to AIForm) so we can use its methods in the handlers
  const formMethods = useAIForm<AITraceStep1FormValues>({ defaultValues });
  const { setValue } = formMethods;

  // Form onChange Handlers
  // -----------------------------------------
  // SchoolType
  const handleSchoolTypeChange = (schoolType: SchoolTypeValue) => {
    setFormValues({
      ...DEFAULT_AI_FORM_VALUES,
      schoolType,
    });

    // reset the dependent fields in the form, as done in the store
    setValue('level', '', { shouldValidate: true });
    setValue('jobFamily', '', { shouldValidate: true });
    setValue('subject', '', { shouldValidate: true });
  };

  // Level
  const handleLevelChange = (event: ChangeEvent<HTMLInputElement>) => {
    setFormValues({
      ...DEFAULT_AI_FORM_VALUES,
      schoolType: formValues.schoolType,
      level: event.target.value,
    });

    setValue('jobFamily', '', { shouldValidate: true });
    setValue('subject', '', { shouldValidate: true });
  };

  // Job Family
  const handleJobFamilyChange = (jobFamily: string) => {
    setFormValues({
      ...DEFAULT_AI_FORM_VALUES,
      schoolType: formValues.schoolType,
      level: formValues.level,
      jobFamily,
    });

    setValue('subject', '', { shouldValidate: true });
  };

  // Subject
  const handleSubjectChange = (event: ChangeEvent<HTMLInputElement>) => {
    setFormValues({
      ...DEFAULT_AI_FORM_VALUES,
      schoolType: formValues.schoolType,
      level: formValues.level,
      jobFamily: formValues.jobFamily,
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
    formMethods,
    formValues,
    handleSchoolTypeChange,
    handleLevelChange,
    handleJobFamilyChange,
    handleSubjectChange,
    handleBackButtonClick,
    onSubmit,
  };
};
