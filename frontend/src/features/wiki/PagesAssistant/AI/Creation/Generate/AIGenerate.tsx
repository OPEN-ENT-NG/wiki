import { Flex, Stepper, useEdificeClient } from '@edifice.io/react';
import { useTranslation } from 'react-i18next';
import { IconClock } from '@edifice.io/react/icons';
import Lottie from 'lottie-react';
import loadingAnimation from '../../../../../../animations/AILoading.json';
import { AICreationType, useAIGenerate } from './useAIGenerate';

const STEPPER_CONFIG: Record<
  AICreationType,
  { currentStep: number; nbSteps: number }
> = {
  sequence: { currentStep: 3, nbSteps: 4 },
  trace: { currentStep: 1, nbSteps: 3 },
};

export interface AIGenerateProps {
  type: AICreationType;
}

export const AIGenerate = ({ type }: AIGenerateProps) => {
  const { structureLoading } = useAIGenerate(type);

  const { appCode } = useEdificeClient();
  const { t } = useTranslation(appCode);

  const { currentStep, nbSteps } = STEPPER_CONFIG[type];

  return (
    <Flex justify="center">
      <div className="col-12 col-md-10 col-lg-8">
        <div className="my-24">
          {structureLoading && (
            <div>
              <Stepper currentStep={currentStep} nbSteps={nbSteps} />
              <h2 className="mt-16">
                {t('wiki.assistant.ai.step3.structure.loading.title', {
                  ns: appCode,
                })}
              </h2>
              <div className="text-center">
                <Flex justify="center" align="center">
                  <Lottie
                    animationData={loadingAnimation}
                    loop={true}
                    style={{ width: 250 }}
                  />
                </Flex>
                <h3 className="mt-16">
                  {t('wiki.assistant.ai.step3.structure.loading.description', {
                    ns: appCode,
                  })}
                </h3>
                <Flex justify="center" className="text-gray-700 mt-8" gap="4">
                  <IconClock />
                  {t('wiki.assistant.ai.step3.structure.loading.subtitle', {
                    ns: appCode,
                  })}
                </Flex>
              </div>
            </div>
          )}
        </div>
      </div>
    </Flex>
  );
};
