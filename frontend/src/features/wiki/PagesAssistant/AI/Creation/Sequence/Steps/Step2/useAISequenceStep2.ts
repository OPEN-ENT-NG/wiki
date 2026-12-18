import { useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router-dom';
import {
  Objective,
  ObjectivesFormValues,
} from '~/components/AI/AIForm/AIFormObjectives/AIFormObjectives';
import { OptionalFieldsFormValues } from '~/components/AI/AIForm/AIFormOptionalFields/AIFormOptionalFields';
import {
  AIFormSequenceFieldValues,
  AIFormSequenceType,
} from '~/components/AI/AIForm/AIFormSequenceField/AIFormSequenceField';
import {
  usePagesAssistantActions,
  useSequenceFormValuesStore,
} from '~/store/assistant/sequence/sequenceStore';

export type AISequenceStep2FormValues = AIFormSequenceFieldValues &
  ObjectivesFormValues &
  OptionalFieldsFormValues;

export const useAISequenceStep2 = () => {
  // get the Form Values from the Store
  const formValues = useSequenceFormValuesStore();
  const { setFormValues } = usePagesAssistantActions();

  const navigate = useNavigate();
  const params = useParams();

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  const defaultValues: AISequenceStep2FormValues = {
    sequenceType: formValues.sequenceType,
    sequenceContentProgram: formValues.sequenceContentProgram,
    sequenceContentTheme: formValues.sequenceContentTheme,
    seancesCount: formValues.seancesCount,
    seancesDuration: formValues.seancesDuration,
    objectives: formValues.objectives,
    priorKnowledge: formValues.priorKnowledge,
    accroche: formValues.accroche,
    difficulties: formValues.difficulties,
    inclusion: formValues.inclusion,
  };

  const objectives: string[] = [
    t('wiki.assistant.ai.form.objectives.dropdown.memoriser', 'Mémoriser'),
    t('wiki.assistant.ai.form.objectives.dropdown.comprendre', 'Comprendre'),
    t('wiki.assistant.ai.form.objectives.dropdown.appliquer', 'Appliquer'),
    t('wiki.assistant.ai.form.objectives.dropdown.analyser', 'Analyser'),
    t('wiki.assistant.ai.form.objectives.dropdown.evaluer', 'Evaluer'),
    t('wiki.assistant.ai.form.objectives.dropdown.creer', 'Créer'),
    t('wiki.assistant.ai.form.objectives.dropdown.autre', 'Autre'),
  ];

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

  const handleSequenceSeanceCountChange = (seancesCount: number) => {
    setFormValues({ ...formValues, seancesCount });
  };

  const handleSequenceSeanceDurationChange = (seancesDuration: number) => {
    setFormValues({ ...formValues, seancesDuration });
  };

  const handleObjectivesChange = (objectives: Objective[]) => {
    setFormValues({ ...formValues, objectives });
  };

  const handlePriorKnowledgeChange = (priorKnowledge: string) => {
    setFormValues({ ...formValues, priorKnowledge });
  };

  const handleAccrocheChange = (accroche: string) => {
    setFormValues({ ...formValues, accroche });
  };

  const handleDifficultiesChange = (difficulties: string) => {
    setFormValues({ ...formValues, difficulties });
  };

  const handleInclusionChange = (inclusion: string) => {
    setFormValues({ ...formValues, inclusion });
  };

  // submit function called by react hook form:
  // - add values to store
  // - navigate to wiki generation
  const onSubmit = async (step2FormValues: AISequenceStep2FormValues) => {
    setFormValues({ ...formValues, ...step2FormValues });
    navigate(
      `/id/${params.wikiId}/pages/assistant/ai/creation/sequence/generate`,
    );
  };

  const handleBackButtonClick = () => {
    navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/sequence/step1`);
  };

  return {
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
  };
};
