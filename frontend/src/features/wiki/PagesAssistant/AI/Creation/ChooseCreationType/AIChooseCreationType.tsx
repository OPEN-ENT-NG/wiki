import {
  Button,
  Flex,
  Grid,
  LoadingScreen,
  RadioCard,
  useEdificeClient,
  useHasWorkflow,
} from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { AISequencePreview } from './AICreationTypePreviews/AISequencePreview';
import { useState } from 'react';
import { AITracePreview } from './AICreationTypePreviews/AITracePreview';
import { IconRafterRight } from '@edifice.io/react/icons';
import { useNavigate, useParams } from 'react-router-dom';
import { AIStepLayout } from '~/components/AI/AIStepLayout/AIStepLayout';
import { AIStepHeader } from '~/components/AI/AIStepHeader/AIStepHeader';
import './AIChooseCreationType.css';
import { workflows } from '~/config';
import { PageError } from '~/routes/errors';

export type RenderType = 'sequence' | 'trace';

export const AIChooseCreationType = () => {
  const [selectedType, setSelectedType] = useState<RenderType>();

  const params = useParams();
  const navigate = useNavigate();

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);
  const { t: tPortal } = useTranslation();

  const hasGenerateWorkflow = useHasWorkflow(workflows.generate);
  const hasGenerateSequenceWorkflow = useHasWorkflow(
    workflows.generateSequence,
  );

  // The user's choice wins; otherwise default to the first available workflow
  const type: RenderType | undefined =
    selectedType ??
    (hasGenerateSequenceWorkflow
      ? 'sequence'
      : hasGenerateWorkflow
        ? 'trace'
        : undefined);

  const handleCancelButton = () => {
    navigate(`/id/${params.wikiId}/pages/assistant`);
  };

  const handleNextButton = () => {
    switch (type) {
      case 'sequence':
        navigate(
          `/id/${params.wikiId}/pages/assistant/ai/creation/sequence/step1`,
        );
        break;
      case 'trace':
        navigate(
          `/id/${params.wikiId}/pages/assistant/ai/creation/trace/step1`,
        );
        break;
      default:
        break;
    }
  };

  // Workflow rights are still loading
  if (
    hasGenerateWorkflow === undefined ||
    hasGenerateSequenceWorkflow === undefined
  ) {
    return <LoadingScreen />;
  }

  if (!hasGenerateWorkflow && !hasGenerateSequenceWorkflow) {
    return <PageError />;
  }

  return (
    <AIStepLayout>
      <Grid className="ai-choose-creationType">
        {/* Render Choice Radios */}
        <Grid.Col sm="5" xl="7">
          <AIStepHeader
            title={t(
              'wiki.assistant.ai.choose.render.title',
              'Création assistée',
            )}
            description={t(
              'wiki.assistant.ai.choose.render.description',
              'Choisissez ce que vous souhaitez générer',
            )}
            currentStep={0}
            nbSteps={5}
          />
          <div className="ai-choose-creationType__question">
            {t(
              'wiki.assistant.ai.choose.render.question',
              'Quel type de rendu souhaitez-vous ?',
            )}
          </div>
          <Flex
            direction="column"
            className="ai-choose-creationType__radios"
            fill
          >
            {hasGenerateSequenceWorkflow && (
              <RadioCard
                selectedValue={type ?? ''}
                value="sequence"
                model={type}
                label={t(
                  'wiki.assistant.ai.choose.render.radio.sequence.label',
                  "Plan de séquence pour l'enseignant",
                )}
                description={t(
                  'wiki.assistant.ai.choose.render.radio.sequence.description',
                  'Le déroulé suggéré à l’enseignant pour conduire une séquence, séance par séance.',
                )}
                onChange={() => {
                  setSelectedType('sequence');
                }}
              ></RadioCard>
            )}
            {hasGenerateWorkflow && (
              <RadioCard
                selectedValue={type ?? ''}
                value="trace"
                model={type}
                label={t(
                  'wiki.assistant.ai.choose.render.radio.trace.label',
                  'Traces écrites pour les élèves',
                )}
                description={t(
                  'wiki.assistant.ai.choose.render.radio.trace.description',
                  "Ce que l'élève consulte, retient, révise.",
                )}
                onChange={() => {
                  setSelectedType('trace');
                }}
              ></RadioCard>
            )}
            <Flex justify="end" className="ai-choose-render__navigation">
              <Button
                variant="ghost"
                color="tertiary"
                onClick={handleCancelButton}
              >
                {tPortal('cancel')}
              </Button>
              <Button
                variant="filled"
                color="primary"
                rightIcon={<IconRafterRight />}
                onClick={handleNextButton}
              >
                {tPortal('next')}
              </Button>
            </Flex>
          </Flex>
        </Grid.Col>

        {/* Render Previews */}
        <Grid.Col sm="3" xl="5">
          <Flex
            direction="column"
            gap="12"
            className="ai-choose-creationType__preview"
          >
            {type === 'sequence' && <AISequencePreview />}
            {type === 'trace' && <AITracePreview />}
          </Flex>
        </Grid.Col>
      </Grid>
    </AIStepLayout>
  );
};
