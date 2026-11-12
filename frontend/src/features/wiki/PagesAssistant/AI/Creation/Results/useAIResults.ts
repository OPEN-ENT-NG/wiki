import { odeServices } from '@edifice.io/client';
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { WikiDto } from '~/models';
import {
  DEFAULT_AI_FORM_VALUES as DEFAULT_SEQUENCE_FORM_VALUES,
  usePagesAssistantActions as useSequenceActions,
  usePagesStructureStore as useSequencePagesStructure,
} from '~/store/assistant/sequence/sequenceStore';
import {
  DEFAULT_AI_FORM_VALUES as DEFAULT_TRACE_FORM_VALUES,
  usePagesAssistantActions as useTraceActions,
  usePagesStructureStore as useTracePagesStructure,
} from '~/store/assistant/trace/traceStore';
import { AICreationType } from '../Generate/useAIGenerate';

/**
 * Handles the AI Results logic for both Sequence and Trace creation types:
 * - returns the generated pages structure from the matching store
 * - polls the wiki to check if content generation is over (wiki.aiMetadata.contentGenerated is true)
 * - resets the matching form values and goes back to the assistant home on cancel
 *
 * @param type the AI creation type ('sequence' or 'trace')
 */
export const useAIResults = (type: AICreationType) => {
  const [contentFinished, setContentFinished] = useState(false);
  const [generatedWiki, setGeneratedWiki] = useState<WikiDto>();

  const sequencePagesStructure = useSequencePagesStructure();
  const tracePagesStructure = useTracePagesStructure();
  const sequenceActions = useSequenceActions();
  const traceActions = useTraceActions();

  const params = useParams();
  const navigate = useNavigate();

  const pagesStructure =
    type === 'sequence' ? sequencePagesStructure : tracePagesStructure;

  const resetFormValues = () => {
    if (type === 'sequence') {
      sequenceActions.setFormValues(DEFAULT_SEQUENCE_FORM_VALUES);
    } else {
      traceActions.setFormValues(DEFAULT_TRACE_FORM_VALUES);
    }
  };

  useEffect(() => {
    const intervalId = setInterval(async () => {
      const wikiResponse = await odeServices
        .http()
        .get<WikiDto>(`/wiki/${params.wikiId}`);

      if (wikiResponse.aiMetadata?.contentGenerated) {
        clearInterval(intervalId);
        setContentFinished(true);
        setGeneratedWiki(wikiResponse);
      }
    }, 5000);

    // Cleanup: stop interval when component unmounts
    return () => {
      if (intervalId) clearInterval(intervalId);
    };
  }, [params.wikiId]);

  const handleCancelButtonClick = () => {
    resetFormValues();
    navigate(`/id/${params.wikiId}/pages/assistant`);
  };

  return {
    contentFinished,
    generatedWiki,
    pagesStructure,
    handleCancelButtonClick,
  };
};
