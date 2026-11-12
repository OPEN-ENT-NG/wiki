import { useNavigate, useParams } from 'react-router-dom';
import {
  usePagesAssistantActions,
  useTraceFormValuesStore,
} from '~/store/assistant/trace/traceStore';
import { AIFormSequenceType } from '~/components/AI/AIForm/AIFormSequenceField/AIFormSequenceField';

export interface AITraceStep2FormValues {
  sequenceType: AIFormSequenceType;
  sequenceContentProgram: string;
  sequenceContentTheme: string;
  keywords?: string;
}

export const useAITraceStep2 = () => {
  // get the Form Values from the Store
  const formValues = useTraceFormValuesStore();
  const { setFormValues } = usePagesAssistantActions();

  const navigate = useNavigate();
  const params = useParams();

  const defaultValues: AITraceStep2FormValues = {
    sequenceType: formValues.sequenceType,
    sequenceContentProgram: formValues.sequenceContentProgram,
    sequenceContentTheme: formValues.sequenceContentTheme,
    keywords: formValues.keywords,
  };

  const handleSequenceTypeChange = (sequenceType: AIFormSequenceType) => {
    setFormValues({
      ...formValues,
      sequenceType,
    });
  };

  const handleSequenceProgramChange = (sequenceProgram: string) => {
    setFormValues({ ...formValues, sequenceContentProgram: sequenceProgram });
  };

  const handleSequenceThemeChange = (sequenceTheme: string) => {
    setFormValues({ ...formValues, sequenceContentTheme: sequenceTheme });
  };

  const handleKeywordsChange = (keywords: string) => {
    setFormValues({ ...formValues, keywords });
  };

  // submit function called by react hook form:
  // - add values to store
  // - navigate to wiki generation
  const onSubmit = async (step2FormValues: AITraceStep2FormValues) => {
    setFormValues({ ...formValues, ...step2FormValues });
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/trace/generate`);
  };

  const handleBackButtonClick = () => {
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/trace/step1`);
  };

  return {
    defaultValues,
    formValues,
    handleSequenceTypeChange,
    handleSequenceProgramChange,
    handleSequenceThemeChange,
    handleKeywordsChange,
    handleBackButtonClick,
    onSubmit,
  };
};
