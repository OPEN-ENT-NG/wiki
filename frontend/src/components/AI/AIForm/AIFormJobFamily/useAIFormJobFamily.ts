import { useFormContext } from 'react-hook-form';
import {
  usePagesAssistantActions,
  useSequenceFormValuesStore,
} from '~/store/assistant/sequence/sequenceStore';

export interface JobFamilyFormValues {
  jobFamily: string;
}

export const useAIFormJobFamily = () => {
  const { control } = useFormContext<JobFamilyFormValues>();
  const formValues = useSequenceFormValuesStore();
  const { setFormValues } = usePagesAssistantActions();

  const handleJobFamilyChange = (jobFamily: string) => {
    setFormValues({
      ...formValues,
      jobFamily,
    });
  };

  return {
    control,
    handleJobFamilyChange,
  };
};
