import { odeServices } from '@edifice.io/client';
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { WikiDto } from '~/models';
import { AIService } from '~/services/api/assistant/assistant.service';
import { GenerateTraceRequestDto } from '~/services/api/assistant/assistant.types';
import {
  AITraceFormValues,
  usePagesAssistantActions,
  useTraceFormValuesStore,
} from '~/store/assistant/trace/traceStore';

/**
 * Handles the AITraceGenerate logic:
 * - calls the AI generation API with the form values
 * - polls the wiki to check if generation is over (wiki.aiMetadata.structureGenerated is true)
 * - returns an object with a 'structureLoading' boolean to be used by the component to show loading animation in the button.
 *
 * @returns hook to handle AITraceGenerate logic.
 */
export const useAITraceGenerate = () => {
  const [structureLoading, setStructureLoading] = useState<boolean>(false);

  const formValues = useTraceFormValuesStore();
  const { setPagesStructure } = usePagesAssistantActions();

  const navigate = useNavigate();
  const params = useParams();

  const formValuesToDto = (formValues: AITraceFormValues) => {
    return {
      wikiId: params.wikiId || '',
      level: formValues.level,
      subject: formValues.subject,
      sequence:
        formValues.sequenceContentProgram || formValues.sequenceContentTheme,
      keywords: formValues.keywords,
    };
  };

  useEffect(() => {
    let intervalId: NodeJS.Timeout | null = null;

    const generate = async () => {
      setStructureLoading(true);

      const generateTraceRequestDto: GenerateTraceRequestDto =
        formValuesToDto(formValues);

      await AIService.generateTrace(generateTraceRequestDto);

      intervalId = setInterval(async () => {
        const wikiResponse = await odeServices
          .http()
          .get<WikiDto>(`/wiki/${params.wikiId}`);

        if (wikiResponse.aiMetadata?.structureGenerated) {
          if (intervalId) clearInterval(intervalId);
          setStructureLoading(false);

          setPagesStructure(
            wikiResponse.pages.map((page) => ({ title: page.title })),
          );

          navigate(`/id/${params.wikiId}/pages/assistant/ai/creation/results`);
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
