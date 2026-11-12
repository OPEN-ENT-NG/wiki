import { odeServices } from '@edifice.io/client';
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { WikiDto } from '~/models';
import { AIService } from '~/services/api/assistant/assistant.service';
import {
  GeneratedPageStructure,
  GenerateSequenceRequestDto,
  GenerateTraceRequestDto,
} from '~/services/api/assistant/assistant.types';
import {
  AISequenceFormValues,
  usePagesAssistantActions as useSequenceActions,
  useSequenceFormValuesStore,
} from '~/store/assistant/sequence/sequenceStore';
import {
  AITraceFormValues,
  usePagesAssistantActions as useTraceActions,
  useTraceFormValuesStore,
} from '~/store/assistant/trace/traceStore';

export type AICreationType = 'sequence' | 'trace';

const sequenceFormValuesToDto = (
  formValues: AISequenceFormValues,
  wikiId: string,
): GenerateSequenceRequestDto => ({
  wikiId,
  schoolType: formValues.schoolType,
  level: formValues.level,
  jobFamily: formValues.jobFamily,
  subject: formValues.subject,
  content: formValues.sequenceContentProgram || formValues.sequenceContentTheme,
  seanceCount: formValues.seancesCount,
  seanceDuration: formValues.seancesDuration === 1 ? 60 : 120,
  objectives: formValues.objectives,
  priorKnowledge: formValues.priorKnowledge,
  hook: formValues.accroche,
  difficulties: formValues.difficulties,
  inclusion: formValues.inclusion,
});

const traceFormValuesToDto = (
  formValues: AITraceFormValues,
  wikiId: string,
): GenerateTraceRequestDto => ({
  wikiId,
  level: formValues.level,
  subject: formValues.subject,
  sequence:
    formValues.sequenceContentProgram || formValues.sequenceContentTheme,
  keywords: formValues.keywords,
});

interface AIGenerateConfig {
  generate: () => Promise<unknown>;
  setPagesStructure: (pagesStructure: GeneratedPageStructure[]) => void;
  resultsPath: string;
}

/**
 * Handles the AI Generate logic for both Sequence and Trace creation types:
 * - calls the matching AI generation API with the form values of the matching store
 * - polls the wiki to check if generation is over (wiki.aiMetadata.structureGenerated is true)
 * - stores the generated pages structure and navigates to the matching results page
 *
 * @param type the AI creation type ('sequence' or 'trace')
 * @returns an object with a 'structureLoading' boolean to be used by the component to show the loading animation.
 */
export const useAIGenerate = (type: AICreationType) => {
  const [structureLoading, setStructureLoading] = useState<boolean>(false);

  const sequenceFormValues = useSequenceFormValuesStore();
  const traceFormValues = useTraceFormValuesStore();
  const sequenceActions = useSequenceActions();
  const traceActions = useTraceActions();

  const navigate = useNavigate();
  const params = useParams();
  const wikiId = params.wikiId || '';

  // Sequence and Trace Generation configuration:
  // - the AI Service method to call with the corresponding Form Values
  // - the Page Structure results corresponding store
  // - the route path to go next
  const configs: Record<AICreationType, AIGenerateConfig> = {
    sequence: {
      generate: () =>
        AIService.generateSequence(
          sequenceFormValuesToDto(sequenceFormValues, wikiId),
        ),
      setPagesStructure: sequenceActions.setPagesStructure,
      resultsPath: 'sequence/results',
    },
    trace: {
      generate: () =>
        AIService.generateTrace(traceFormValuesToDto(traceFormValues, wikiId)),
      setPagesStructure: traceActions.setPagesStructure,
      resultsPath: 'trace/results',
    },
  };
  const config = configs[type];

  useEffect(() => {
    let intervalId: NodeJS.Timeout | null = null;

    const generate = async () => {
      setStructureLoading(true);

      await config.generate();

      intervalId = setInterval(async () => {
        const wikiResponse = await odeServices
          .http()
          .get<WikiDto>(`/wiki/${params.wikiId}`);

        if (wikiResponse.aiMetadata?.structureGenerated) {
          if (intervalId) clearInterval(intervalId);
          setStructureLoading(false);

          config.setPagesStructure(
            wikiResponse.pages.map((page) => ({ title: page.title })),
          );

          navigate(
            `/id/${params.wikiId}/pages/assistant/ai/creation/${config.resultsPath}`,
          );
        }
      }, 3000);
    };

    generate();

    // Cleanup: stop interval when component unmounts
    return () => {
      if (intervalId) clearInterval(intervalId);
    };
  }, []);

  return {
    structureLoading,
  };
};
